#!/usr/bin/env python3
"""Aggregate independent, provenance-checked DEM samples without fitting a runtime kernel."""
import argparse
import json
import math
import re
from pathlib import Path
from geomorph_contract import load_catalog

def _overlap(a,b,epsilon=0.0):
    """Positive-area overlap, with a unit-aware tolerance for float round-off."""
    return (min(a[2],b[2])-max(a[0],b[0])>epsilon
            and min(a[3],b[3])-max(a[1],b[1])>epsilon)

def aggregate(profile, paths):
    if profile not in {p["id"] for p in load_catalog()["profiles"]}:
        raise ValueError("unknown profile")
    rows=[json.loads(Path(p).read_text(encoding="utf-8")) for p in paths]
    if not rows:raise ValueError("empty samples")
    ids=set();hashes=set();train=[];holdout=[];spatial_unverified=[];surface_types=set()
    for r in rows:
        if r.get("schema")!="realscale:geomorph_sample/v1" or r.get("profile_id")!=profile:
            raise ValueError("incompatible sample")
        s=r["source"];sid=s["sample_id"];digest=s["source_sha256"]
        if sid in ids or digest in hashes:raise ValueError("duplicate sample id or source hash")
        if not re.fullmatch(r"[0-9a-fA-F]{64}",digest):raise ValueError("invalid SHA-256 provenance")
        ids.add(sid);hashes.add(digest)
        if not r["strict_sea_relative_height_eligibility"]["eligible"]:continue
        if "spatial" not in r or "native_bounds_m" not in r["spatial"] or "geographic_bounds_deg" not in r["spatial"]:
            raise ValueError("sample lacks spatial provenance")
        detail=float(r["spatial"]["detail_limit_m"])
        if not math.isfinite(detail) or detail<=0:raise ValueError("invalid native DEM resolution")
        surface_types.add(s["surface_type"])
        if s["split"]=="train":train.append(r)
        elif s["split"]=="holdout":holdout.append(r)
        else:raise ValueError("unknown split")
    if len(surface_types)!=1:raise ValueError("do not mix DTM and DSM samples in one profile")
    eligible=train+holdout
    if len(train)<3 or len(holdout)<2:raise ValueError("need >=3 eligible train and >=2 holdout samples")
    for i,a in enumerate(eligible):
        for b in eligible[i+1:]:
            sa,sb=a["source"],b["source"];spa,spb=a["spatial"],b["spatial"]
            if sa["crs"]==sb["crs"] and _overlap(spa["native_bounds_m"],spb["native_bounds_m"],epsilon=1e-6):
                raise ValueError("overlapping DEM samples in the same projected CRS")
            ga,gb=spa["geographic_bounds_deg"],spb["geographic_bounds_deg"]
            if ga[0]>ga[2] or gb[0]>gb[2]:
                spatial_unverified.append([sa["sample_id"],sb["sample_id"]])
            elif _overlap(ga,gb,epsilon=1e-9):
                raise ValueError("geographic sample bounds overlap; samples are not independent")
    roughness_scales=sorted(set.intersection(*[
        set(r["stats"]["residual_rms_m_by_smoothing_m"]) for r in eligible
    ]))
    variogram_lags=sorted(set.intersection(*[
        set(r["stats"]["semivariograms"]) for r in eligible
    ]),key=int)
    features=["relief_p95_p05_m","slope_p50_deg","slope_p95_deg","abs_laplacian_p95_per_m"]
    features += [f"roughness_rms_{scale}m" for scale in roughness_scales]
    features += [f"semivariogram_log_anisotropy_lag_{lag}" for lag in variogram_lags]
    def vector(r):
        s=r["stats"]
        values=[s["relief_p95_p05_m"],s["slope_deg"]["p50"],s["slope_deg"]["p95"],
                s["abs_laplacian_per_m"]["p95"]]
        values += [s["residual_rms_m_by_smoothing_m"][scale] for scale in roughness_scales]
        values += [math.log1p(s["semivariograms"][lag]["x_m2"])
                   -math.log1p(s["semivariograms"][lag]["z_m2"]) for lag in variogram_lags]
        if not all(math.isfinite(v) for v in values):raise ValueError("non-finite metric")
        return values
    resolutions=[float(r["spatial"]["detail_limit_m"]) for r in eligible]
    return {"schema":"realscale:geomorph_evidence/v2","profile_id":profile,
        "status":"measured_distribution_not_runtime_fit","features":features,
        "sample_counts":{"train":len(train),"holdout":len(holdout)},
        "native_resolution_m":{"min":min(resolutions),"max":max(resolutions),
            "all_samples_1m_or_finer":max(resolutions)<=1.0},
        "spatial_independence":{"checked":not spatial_unverified,"unverified_pairs":spatial_unverified},
        "train":[{"source":r["source"],"spatial":r["spatial"],"vector":vector(r)} for r in train],
        "holdout":[{"source":r["source"],"spatial":r["spatial"],"vector":vector(r)} for r in holdout],
        "warning":"Distinct DEM samples and holdout vectors do not certify a physical process model. No detail below the coarsest native source resolution is inferred."}

if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("--profile",required=True);p.add_argument("--out",type=Path,required=True);p.add_argument("samples",nargs="+")
    a=p.parse_args();result=aggregate(a.profile,a.samples)
    a.out.parent.mkdir(parents=True,exist_ok=True)
    a.out.write_text(json.dumps(result,indent=2,allow_nan=False)+"\n",encoding="utf-8")
