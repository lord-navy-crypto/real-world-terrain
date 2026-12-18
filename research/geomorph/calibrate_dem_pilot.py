#!/usr/bin/env python3
"""Fit actual exported Java shape samples to independent GLO-30 DSM windows.
Do not confuse candidate-window labels with surveyed geomorphology ground truth.
30 m sampling cannot resolve 1 m relief; preserve micro parameters.
"""
import argparse, hashlib, json, math, pathlib, urllib.request
import numpy as np
import rasterio
from rasterio.transform import from_origin
from rasterio.warp import reproject, Resampling, transform

# Separate 1.92km windows for training and held-out validation. Labels are
# candidate regional analogs, not hand-segmented landform polygons.
SITES={
 "exfoliation_domes":[("Yosemite Half Dome",37.745,-119.535),("Yosemite North Dome",37.755,-119.560)],
 "tributary_gorges":[("Grand Canyon south tributaries",36.080,-112.085),("Grand Canyon east tributaries",36.075,-111.880)],
 "lava_flow_lobes":[("Craters of the Moon north flows",43.425,-113.520),("Craters of the Moon south flows",43.391,-113.515)],
 "sand_sheets":[("White Sands north",32.865,-106.270),("White Sands south",32.810,-106.255)],
}
SOURCE="https://registry.opendata.aws/copernicus-dem/"
def tile(lat,lon):
    a,b=math.floor(lat),math.floor(lon)
    name=f"Copernicus_DSM_COG_10_{'N' if a>=0 else 'S'}{abs(a):02d}_00_{'E' if b>=0 else 'W'}{abs(b):03d}_00_DEM"
    return f"https://copernicus-dem-30m.s3.amazonaws.com/{name}/{name}.tif",name
def window(lat,lon,cache):
    url,name=tile(lat,lon);file=cache/(name+".tif")
    if not file.exists():
        with urllib.request.urlopen(url,timeout=100) as r, file.open("wb") as f:
            import shutil
            shutil.copyfileobj(r,f)
    crs=f"EPSG:{32600+int((lon+180)//6)+1}"
    xx,yy=transform("EPSG:4326",crs,[lon],[lat])
    dst=np.full((64,64),np.nan,dtype=np.float32)
    with rasterio.open(file) as src:
        reproject(source=rasterio.band(src,1),destination=dst,
            dst_transform=from_origin(xx[0]-960, yy[0]+960,30,30),dst_crs=crs,
            dst_nodata=np.nan,resampling=Resampling.bilinear)
    if not np.isfinite(dst).all():raise ValueError("incomplete DEM window "+name)
    return dst,{"url":url,"sha256":hashlib.sha256(file.read_bytes()).hexdigest(),"crs":crs,"spacing_m":30}
def metrics(h):
    h=np.asarray(h,dtype=np.float64)
    dy,dx=np.gradient(h,30)
    relief=float(np.percentile(h,95)-np.percentile(h,5))
    slope=np.degrees(np.arctan(np.hypot(dx,dy)))
    # Direction-averaged RMS increment at three scales; metric units retained.
    inc=[]
    for lag in (1,4,12):
        inc.append(float(np.sqrt((np.mean((h[:,lag:]-h[:,:-lag])**2)+np.mean((h[lag:,:]-h[:-lag,:])**2))/2)))
    return np.array([relief,float(np.median(slope)),float(np.percentile(slope,90)),*inc])
def loss(a,b):
    return float(np.mean(np.abs(np.log((a+.1)/(b+.1)))))
def main():
    ap=argparse.ArgumentParser();ap.add_argument("--candidates",type=pathlib.Path,required=True);ap.add_argument("--output",type=pathlib.Path,required=True);ap.add_argument("--cache",type=pathlib.Path,required=True);a=ap.parse_args()
    a.cache.mkdir(parents=True,exist_ok=True);a.output.parent.mkdir(parents=True,exist_ok=True)
    report={"source":SOURCE,"dataset":"Copernicus GLO-30 DSM","spacing_m":30,"window_m":1920,"metrics":["relief_p95_p05_m","slope_p50_deg","slope_p90_deg","rms_increment_30m","rms_increment_120m","rms_increment_360m"],"method":"minimize mean absolute log metric ratio on training only; evaluate separate location on holdout; 3 kernel seeds averaged","runtime_coefficients_changed":False,"results":[]}
    for name,locations in SITES.items():
        try:
            targets=[]
            for label,lat,lon in locations:
                h,meta=window(lat,lon,a.cache);targets.append({"label":label,"lat":lat,"lon":lon,**meta,"metrics":metrics(h).tolist()})
            candidates={}
            for f in a.candidates.glob(name+"__*.f32"):
                _,amp,wave,seed=f.stem.split("__")
                candidates.setdefault((float(amp),float(wave)),[]).append(metrics(np.fromfile(f,dtype="<f4").reshape(64,64)))
            if not candidates or any(len(x)!=3 for x in candidates.values()):raise ValueError("missing actual Java candidate samples")
            values={k:np.mean(v,axis=0) for k,v in candidates.items()}
            train=np.array(targets[0]["metrics"]);hold=np.array(targets[1]["metrics"])
            best=min(values,key=lambda k:loss(values[k],train))
            # Pick the original values directly from runtime catalog.
            catalog=json.loads(pathlib.Path(__file__).with_name("catalog.json").read_text())
            p=next(p["prototype_parameters"] for p in catalog["profiles"] if p["id"]==name)
            baseline=(float(p["amplitude_m"]),float(p["wavelength_m"]))
            report["results"].append({"profile":name,"status":"pilot_fit","sites":targets,"baseline":dict(amplitude_m=baseline[0],wavelength_m=baseline[1],train_loss=loss(values[baseline],train),holdout_loss=loss(values[baseline],hold)),"candidate":dict(amplitude_m=best[0],wavelength_m=best[1],train_loss=loss(values[best],train),holdout_loss=loss(values[best],hold),metrics=values[best].tolist())})
        except Exception as e:
            report["results"].append({"profile":name,"status":"unavailable","error":str(e)})
        a.output.write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report,indent=2))
    if not all(r["status"]=="pilot_fit" for r in report["results"]):raise SystemExit("one or more real-data pilot fits could not be completed")
if __name__=="__main__":main()
