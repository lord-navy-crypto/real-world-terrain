"""Measure satellite-observed historic water occurrence (JRC GSW v1.4, 1984–2021).
Diagnostic only: occurrence is not depth or a field label, not a terrain calibration target."""
import argparse,concurrent.futures,hashlib,json,math,pathlib
from osgeo import gdal,osr
import numpy as np
gdal.UseExceptions()
for k,v in [('GDAL_DISABLE_READDIR_ON_OPEN','EMPTY_DIR'),('GDAL_HTTP_TIMEOUT','12'),('GDAL_HTTP_MAX_RETRY','0'),('GDAL_CACHEMAX','128')]:gdal.SetConfigOption(k,v)
def label(x,pos,neg):return f'{abs(x)}{pos if x>=0 else neg}'
def tile(lat,lon):return label(10*math.floor(lon/10),'E','W')+'_'+label(10*math.ceil(lat/10),'N','S')
def job(group,maskdir):
 key,ss=group;url=f'https://storage.googleapis.com/global-surface-water/downloads2021/occurrence/occurrence_{key}v1_4_2021.tif';out=[]
 try:ds=gdal.Open('/vsicurl/'+url)
 except Exception as e:return [dict(s,status='unavailable',source_url=url,error=str(e)) for s in ss]
 for s in ss:
  try:
   lat,lon=s['lat'],s['lon'];zone=min(60,int((lon+180)//6)+1);epsg=(32600 if lat>=0 else 32700)+zone
   src=osr.SpatialReference();src.ImportFromEPSG(4326);src.SetAxisMappingStrategy(osr.OAMS_TRADITIONAL_GIS_ORDER)
   dst=osr.SpatialReference();dst.ImportFromEPSG(epsg);dst.SetAxisMappingStrategy(osr.OAMS_TRADITIONAL_GIS_ORDER)
   x,y,_=osr.CoordinateTransformation(src,dst).TransformPoint(lon,lat)
   g=gdal.Warp('',ds,format='MEM',dstSRS=f'EPSG:{epsg}',outputBounds=(x-960,y-960,x+960,y+960),width=64,height=64,resampleAlg=gdal.GRA_NearestNeighbour,dstNodata=255,outputType=gdal.GDT_Byte)
   a=np.asarray(g.ReadAsArray(),dtype=np.uint8);ok=a<=100
   if ok.mean()<.8:raise ValueError('less than 80% valid water observation grid')
   if maskdir is not None:(maskdir/(s['profile']+'__'+s['role']+'.u8')).write_bytes(a.tobytes())
   out.append(dict(s,status='sampled',source_url=url,coverage=float(ok.mean()),observed_any_fraction=float((a[ok]>0).mean()),persistent_fraction=float((a[ok]>=90).mean()),frequent_fraction=float((a[ok]>=50).mean()),sha256=hashlib.sha256(a.tobytes()).hexdigest()))
  except Exception as e:out.append(dict(s,status='unavailable',source_url=url,error=str(e)))
 return out
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--sites',type=pathlib.Path,required=True);p.add_argument('--out',type=pathlib.Path,required=True);p.add_argument('--masks',type=pathlib.Path);a=p.parse_args()
 if a.masks:a.masks.mkdir(parents=True,exist_ok=True)
 m=json.loads(a.sites.read_text());groups={}
 for v in m['profiles']:
  if v['eligibility']=='macro_screen_only' and v['profile'] not in ['meander_floodplain','river_terraces','sea_cliffs','marine_terraces','rocky_shore_platforms','caldera','waterfall_gorge','scroll_bar_floodplain']:continue
  for s in v['sites']:
   groups.setdefault(tile(s['lat'],s['lon']),[]).append(dict(profile=v['profile'],**s))
 rows=[]
 with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
  for res in pool.map(lambda g:job(g,a.masks),groups.items()):
   rows.extend(res);print(len(rows),sum(s['status']=='sampled' for s in rows),flush=True)
 a.out.write_text(json.dumps(dict(dataset='JRC Global Surface Water occurrence v1.4, 1984–2021',scope='diagnostic only; no water-depth data; no runtime hydrology calibration',sites=rows),indent=2)+'\n')
