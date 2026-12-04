#!/usr/bin/env python3
"""Measure meter-native terrain samples without rescaling them or replaying DEMs."""
from __future__ import annotations
import argparse
import hashlib
import json
from pathlib import Path
import numpy as np
from scipy.ndimage import gaussian_filter
from rasterio.warp import transform_bounds
from geomorph_contract import load_catalog, metric_bounds

def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        for chunk in iter(lambda: stream.read(1024*1024), b""):
            digest.update(chunk)
    return digest.hexdigest()

def statistics(h, dx, dz):
    h = np.asarray(h, dtype=np.float64)
    if h.ndim != 2 or min(h.shape) < 32 or not np.isfinite(h).all():
        raise ValueError("need finite DEM with at least 32x32 cells")
    if not np.isfinite([dx,dz]).all() or min(dx,dz) <= 0:
        raise ValueError("invalid metric grid")
    if h.size > 4_000_000:
        raise ValueError("crop to <=4 million source pixels")
    def quant(a):
        return dict(zip(("p05","p25","p50","p75","p95"), map(float,np.percentile(a,[5,25,50,75,95]))))
    gz,gx = np.gradient(h,dz,dx)
    slope = np.degrees(np.arctan(np.hypot(gx,gz)))
    curvature = np.gradient(gx,dx,axis=1)+np.gradient(gz,dz,axis=0)
    amplitudes = {}
    for scale in (10,30,100,300,1000,3000):
        if scale < max(dx,dz)*2 or scale*4 > min(h.shape[0]*dz,h.shape[1]*dx):
            continue
        smooth = gaussian_filter(h,(scale/dz,scale/dx),mode="reflect")
        amplitudes[str(scale)] = float(np.sqrt(np.mean((h-smooth)**2)))
    semivariograms = {}
    for lag in (1,2,4,8,16,32):
        if lag >= min(h.shape):
            continue
        semivariograms[str(lag)] = {
            "lag_x_m":lag*dx,"lag_z_m":lag*dz,
            "x_m2":float(0.5*np.mean((h[:,lag:]-h[:,:-lag])**2)),
            "z_m2":float(0.5*np.mean((h[lag:,:]-h[:-lag,:])**2)),
        }
    q = quant(h)
    return {"min_m":float(h.min()),"max_m":float(h.max()),"elevation_m":q,
            "relief_p95_p05_m":q["p95"]-q["p05"],"slope_deg":quant(slope),
            "laplacian_per_m":quant(curvature),"abs_laplacian_per_m":quant(np.abs(curvature)),"residual_rms_m_by_smoothing_m":amplitudes,
            "semivariograms":semivariograms,"native_spacing_m":[dx,dz],"rows":h.shape[0],"cols":h.shape[1]}

def measure(profile_id, dem, metadata):
    import rasterio
    catalog = load_catalog()
    if profile_id not in {p["id"] for p in catalog["profiles"]}:
        raise ValueError("unknown profile")
    for k in ("dataset","source_url","license_url","vertical_datum","sample_id","source_sha256","split","surface_type","elevation_unit"):
        if not isinstance(metadata.get(k),str) or not metadata[k].strip():
            raise ValueError("missing metadata: "+k)
    if metadata["split"] not in ("train","holdout") or metadata["surface_type"] not in ("DTM","DSM") or metadata["elevation_unit"] != "meter":
        raise ValueError("invalid split, surface type, or vertical unit")
    digest = sha256_file(dem)
    if digest != metadata["source_sha256"]:
        raise ValueError("source hash mismatch")
    with rasterio.open(dem) as src:
        if src.crs is None or not src.crs.is_projected:
            raise ValueError("project to an appropriate local metric CRS first")
        factor = float(src.crs.linear_units_factor[1])
        t = src.transform
        if abs(factor-1)>1e-10 or abs(t.b)>1e-10 or abs(t.d)>1e-10:
            raise ValueError("need axis-aligned metric grid")
        if src.width*src.height > 4_000_000:
            raise ValueError("crop to <=4 million pixels before reading")
        a = src.read(1,masked=True).astype(np.float64)
        if np.ma.getmaskarray(a).any():
            raise ValueError("NoData cells not allowed")
        stats = statistics(a.data,abs(t.a),abs(t.e))
        crs = src.crs.to_string()
        bounds = [float(v) for v in src.bounds]
        geographic_bounds = [float(v) for v in transform_bounds(src.crs, 'EPSG:4326', *src.bounds, densify_pts=41)]
        area_m2 = float(src.width * abs(t.a) * src.height * abs(t.e))
    scale = catalog["scale"]
    # Only an explicitly sea-referenced input can be admitted under this rule.
    # Other datum types need a documented conversion, not an arbitrary offset.
    eligibility = {"eligible":False,"reason":"sea-relative datum not confirmed"}
    if metadata.get("sea_relative_confirmed") is True:
        conversion=metadata.get("vertical_datum_conversion_source")
        offset=metadata.get("vertical_datum_offset_m")
        normalized=metadata.get("vertical_datum_normalized_to_msl") is True
        if not normalized or not isinstance(conversion,str) or not conversion.strip() or type(offset) is not int:
            eligibility={"eligible":False,"reason":"requires documented MSL normalization and an integer datum offset"}
        else:
            try:
                lo,hi = metric_bounds(stats["min_m"],stats["max_m"],
                    datum_offset_m=scale["sea_y"]+offset,min_y=scale["min_y"],max_y=scale["max_y"])
                eligibility = {"eligible":True,"min_y":lo,"max_y":hi,
                    "vertical_datum_offset_m":offset,"conversion_source":conversion}
            except ValueError as exc:
                eligibility = {"eligible":False,"reason":str(exc)}
    detail_limit=max(stats["native_spacing_m"])
    native_resolution={"one_meter_or_finer":detail_limit<=1.0,"detail_limit_m":detail_limit,
        "status":"native_1m_or_finer" if detail_limit<=1.0 else "coarser_source_no_subpixel_detail"}
    return {"schema":"realscale:geomorph_sample/v1","profile_id":profile_id,
            "status":"measured_statistics_not_runtime_fit","source":{**metadata,"crs":crs},
            "stats":stats,"spatial":{"native_bounds_m":bounds,"geographic_bounds_deg":geographic_bounds,
                "area_m2":area_m2,"detail_limit_m":detail_limit,"crs":crs},
            "strict_sea_relative_height_eligibility":eligibility,"native_resolution_eligibility":native_resolution,
            "limitations":["No unobserved 1 m detail is inferred","No vertical compression or datum guessing",
                "No runtime morphology or terrain-quality certification"]}

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--profile",required=True)
    p.add_argument("--dem",type=Path,required=True)
    p.add_argument("--metadata",type=Path,required=True)
    p.add_argument("--out",type=Path,required=True)
    a=p.parse_args()
    result=measure(a.profile,a.dem,json.loads(a.metadata.read_text(encoding="utf-8")))
    a.out.parent.mkdir(parents=True,exist_ok=True)
    a.out.write_text(json.dumps(result,indent=2,allow_nan=False)+"\n",encoding="utf-8")

if __name__=="__main__":
    main()
