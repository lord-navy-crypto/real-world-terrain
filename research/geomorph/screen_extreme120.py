#!/usr/bin/env python3
"""Reproducible independent regional screen, not a fit. Report inaccessible data explicitly."""
import argparse, concurrent.futures, hashlib, json, math, pathlib
from osgeo import gdal
import numpy as np
gdal.UseExceptions()
gdal.SetConfigOption("GDAL_DISABLE_READDIR_ON_OPEN","EMPTY_DIR")
gdal.SetConfigOption("GDAL_HTTP_TIMEOUT","12")
gdal.SetConfigOption("GDAL_HTTP_MAX_RETRY","0")
gdal.SetConfigOption("GDAL_CACHEMAX","96")
BASE="https://copernicus-dem-30m.s3.amazonaws.com/"
ETOPO="https://www.ngdc.noaa.gov/mgg/global/relief/ETOPO2022/data/60s/60s_surface_elev_gtif/ETOPO_2022_v1_60s_N90W180_surface.tif"
def source(domain,lat,lon):
 if domain=="ocean":return ETOPO
 a,b=math.floor(lat),math.floor(lon)
 n=f"Copernicus_DSM_COG_10_{'N' if a>=0 else 'S'}{abs(a):02}_00_{'E' if b>=0 else 'W'}{abs(b):03}_00_DEM"
 return BASE+n+"/"+n+".tif"
def sample(item):
 p,domain,site=item;label,lat,lon=site
 url=source(domain,lat,lon);rec=dict(profile=p,domain=domain,label=label,lat=lat,lon=lon,source_url=url)
 try:
  ds=gdal.Open('/vsicurl/'+url)
  if ds is None:raise ValueError("unavailable")
  # 8 km land center / 60 km marine regional windows; DSM tile edges can reduce valid coverage.
  span=0.035 if domain=="land" else .4
  grid=gdal.Warp("",ds,format="MEM",dstSRS="EPSG:4326",outputBounds=(lon-span,lat-span,lon+span,lat+span),width=128 if domain=="land" else 48,height=128 if domain=="land" else 48,resampleAlg=gdal.GRA_Bilinear,dstNodata=float('nan'),outputType=gdal.GDT_Float32)
  a=np.asarray(grid.ReadAsArray(),dtype='<f4');valid=a[np.isfinite(a)]
  if valid.size<a.size*.8:raise ValueError("less than 80% sample coverage")
  return dict(rec,status="sampled",valid_fraction=float(valid.size/a.size),minimum_m=float(valid.min()),maximum_m=float(valid.max()),p05_m=float(np.percentile(valid,5)),p95_m=float(np.percentile(valid,95)),relief_m=float(np.percentile(valid,95)-np.percentile(valid,5)),sha256=hashlib.sha256(a.tobytes()).hexdigest())
 except Exception as e:return dict(rec,status="unavailable",reason=str(e)[:250])
def main():
 ap=argparse.ArgumentParser();ap.add_argument("--out",required=True,type=pathlib.Path);a=ap.parse_args()
 manifest=json.loads(pathlib.Path(__file__).with_name('extreme120_reference_sites.json').read_text())
 items=[(p['id'],p['domain'],s) for p in manifest['profiles'] for s in p['sites']]
 with concurrent.futures.ThreadPoolExecutor(max_workers=6) as ex:r=list(ex.map(sample,items))
 a.out.parent.mkdir(parents=True,exist_ok=True);a.out.write_text(json.dumps(dict(scope=manifest['scope'],samples=r),indent=2)+'\n')
 print("EXTREME_REFERENCE_SCREEN",sum(x["status"]=="sampled" for x in r),"/",len(r),"sampled; these are not fitted values")
if __name__=="__main__":main()
