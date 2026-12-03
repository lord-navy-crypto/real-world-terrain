#!/usr/bin/env python3
"""Build a multi-sample statistical evidence bundle; never label it a runtime fit."""
import argparse
import json
import math
from pathlib import Path
from geomorph_contract import load_catalog

def aggregate(profile, paths):
    if profile not in {p["id"] for p in load_catalog()["profiles"]}:raise ValueError("unknown profile")
    rows=[json.loads(Path(p).read_text(encoding="utf-8")) for p in paths]
    if not rows:raise ValueError("empty samples")
    ids=set();hashes=set();train=[];holdout=[]
    for r in rows:
        if r["schema"]!="realscale:geomorph_sample/v1" or r["profile_id"]!=profile:raise ValueError("incompatible sample")
        s=r["source"];sid=s["sample_id"];digest=s["source_sha256"]
        if sid in ids or digest in hashes:raise ValueError("duplicate sample id or source hash")
        ids.add(sid);hashes.add(digest)
        if not r["strict_sea_relative_height_eligibility"]["eligible"]:continue
        if s["split"]=="train":train.append(r)
        elif s["split"]=="holdout":holdout.append(r)
        else:raise ValueError("unknown split")
    if len(train)<3 or len(holdout)<2:raise ValueError("need >=3 eligible train and >=2 holdout samples")
    def vector(r):
        s=r["stats"]
        return [s["relief_p95_p05_m"],s["slope_deg"]["p50"],s["slope_deg"]["p95"],s["laplacian_per_m"]["p95"]]
    features=["relief_m","slope_p50_deg","slope_p95_deg","curvature_p95_per_m"]
    for r in train+holdout:
        if not all(math.isfinite(v) for v in vector(r)):raise ValueError("invalid metrics")
    # Preserve joint sample vectors rather than independently mixing marginals.
    return {"schema":"realscale:geomorph_evidence/v1","profile_id":profile,
        "status":"measured_distribution_not_runtime_fit","features":features,
        "train":[{"source":r["source"],"vector":vector(r)} for r in train],
        "holdout":[{"source":r["source"],"vector":vector(r)} for r in holdout],
        "warning":"Geographic independence and native resolution still require audit; distinct hashes alone do not prove independent locations."}
if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("--profile",required=True);p.add_argument("--out",type=Path,required=True);p.add_argument("samples",nargs="+")
    a=p.parse_args();result=aggregate(a.profile,a.samples)
    a.out.parent.mkdir(parents=True,exist_ok=True);a.out.write_text(json.dumps(result,indent=2,allow_nan=False)+"\n")
