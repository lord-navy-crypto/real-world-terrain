#!/usr/bin/env python3
"""Read only real COG windows; record exact sample bytes' hash and source.
Candidate geographic analog labels are not certified geomorph polygons."""
import argparse, concurrent.futures, hashlib,json,math,pathlib,threading
from osgeo import gdal, osr
import numpy as np
gdal.UseExceptions()
gdal.SetConfigOption("GDAL_DISABLE_READDIR_ON_OPEN","EMPTY_DIR")
gdal.SetConfigOption("GDAL_HTTP_TIMEOUT","18")
gdal.SetConfigOption("GDAL_HTTP_MAX_RETRY","1")
gdal.SetConfigOption("GDAL_CACHEMAX","128")
BASE="https://copernicus-dem-30m.s3.amazonaws.com/"
def name(lat,lon):
 a,b=math.floor(lat),math.floor(lon)
 return f"Copernicus_DSM_COG_10_{'N' if a>=0 else 'S'}{abs(a):02}_00_{'E' if b>=0 else 'W'}{abs(b):03}_00_DEM"
def sample(site,ds,url):
 lat,lon=site['lat'],site['lon'];zone=min(60,int((lon+180)//6)+1)
 crs=f"EPSG:{(32600 if lat>=0 else 32700)+zone}"
 src=osr.SpatialReference();src.ImportFromEPSG(4326);src.SetAxisMappingStrategy(osr.OAMS_TRADITIONAL_GIS_ORDER)
 dst=osr.SpatialReference();dst.SetFromUserInput(crs);dst.SetAxisMappingStrategy(osr.OAMS_TRADITIONAL_GIS_ORDER)
 x,y,_=osr.CoordinateTransformation(src,dst).TransformPoint(lon,lat)
 grid=gdal.Warp("",ds,format="MEM",dstSRS=crs,outputBounds=(x-960,y-960,x+960,y+960),width=64,height=64,resampleAlg=gdal.GRA_Bilinear,dstNodata=float("nan"),outputType=gdal.GDT_Float32)
 a=np.asarray(grid.ReadAsArray(),dtype='<f4')
 if a.shape!=(64,64) or not np.isfinite(a).all():raise ValueError("incomplete DEM window (tile edge or nodata)")
 return a,dict(source_url=url,crs=crs,spacing_m=30,window_m=1920,sample_sha256=hashlib.sha256(a.tobytes()).hexdigest(),min_m=float(a.min()),max_m=float(a.max()),flat_fraction=float(np.mean(np.abs(a-np.median(a))<.25)))
def main():
 ap=argparse.ArgumentParser();ap.add_argument("--sites",type=pathlib.Path,required=True);ap.add_argument("--out",type=pathlib.Path,required=True);ap.add_argument("--cache",type=pathlib.Path);ap.add_argument("--workers",type=int,default=12);a=ap.parse_args()
 a.out.mkdir(parents=True,exist_ok=True)
 manifest=json.loads(a.sites.read_text());groups={}
 for p in manifest['profiles']:
  for s in p['sites']:groups.setdefault(name(s['lat'],s['lon']),[]).append((p['profile'],s))
 def load_tile(item):
  n,sites=item;url=BASE+n+'/'+n+'.tif';results=[]
  try:
   local=a.cache/(n+'.tif') if a.cache else None
   ds=gdal.Open(str(local) if local and local.is_file() else '/vsicurl/'+url)
   if ds is None:raise ValueError("tile inaccessible")
  except Exception as e:
   return [dict(profile=p,**s,status="unavailable",source_url=url,error=str(e)) for p,s in sites]
  for p,s in sites:
   try:
    grid,meta=sample(s,ds,url);f=a.out/(p+'__'+s['role']+'.f32');f.write_bytes(grid.tobytes())
    results.append(dict(profile=p,**s,status='sampled',**meta))
   except Exception as e:results.append(dict(profile=p,**s,status="unavailable",source_url=url,error=str(e)))
  return results
 results=[]
 with concurrent.futures.ThreadPoolExecutor(max_workers=a.workers) as pool:
  futures=[pool.submit(load_tile,item) for item in groups.items()]
  for f in concurrent.futures.as_completed(futures):
   results.extend(f.result()); (a.out/'samples.json').write_text(json.dumps(sorted(results,key=lambda r:(r['profile'],r['role'])),indent=2)+'\n')
   print(f"DEM windows {len(results)}/200, sampled={sum(x['status']=='sampled' for x in results)}",flush=True)
if __name__=="__main__":main()
