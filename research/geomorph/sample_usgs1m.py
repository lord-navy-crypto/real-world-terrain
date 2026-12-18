"""Sample USGS 3DEP 1m source tiles at 4m output spacing.
Two spatial windows per selected US analog; not mapped landform polygons."""
import argparse,concurrent.futures,hashlib,json,math,pathlib,urllib.request
from osgeo import gdal,osr
import numpy as np
gdal.UseExceptions()
gdal.SetConfigOption('GDAL_DISABLE_READDIR_ON_OPEN','EMPTY_DIR')
gdal.SetConfigOption('GDAL_HTTP_TIMEOUT','10')
gdal.SetConfigOption('GDAL_HTTP_MAX_RETRY','0')
gdal.SetConfigOption('GDAL_CACHEMAX','128')
# Known public USGS project prefixes; try actual tile names, do not invent successful results.
sites=[
 ('slot_canyon','Buckskin Gulch',37.04,-112.08,['UT_StateWide_2018_A18','AZ_GrandCanyonNP_2019_B19']),
 ('incised_canyon','Grand Canyon',36.08,-112.16,['AZ_GrandCanyonNP_2019_B19']),
 ('tributary_gorges','Grand Canyon tributaries',36.08,-112.085,['AZ_GrandCanyonNP_2019_B19']),
 ('doline_field','Kentucky sinkhole plain',37.07,-86.25,['KY_Statewide_2021_A21','KY_WestCentral_2017_C19']),
 ('sinkhole_chains','Florida karst',28.72,-82.34,['FL_Peninsular_2018_D18','FL_2018PascoCounty_C22']),
 ('drumlin_field','Wisconsin drumlins',43.19,-88.94,['WI_DodgeCo_2017','WI_4CountyStatewide_2017_A17']),
 ('moraine_ridges','Long Island moraine',40.86,-73.2,['NY_LongIsland_A24','NY_LI19_2014']),
 ('terminal_moraine_arcs','Long Island glacial moraine',40.88,-73.17,['NY_LongIsland_A24','NY_LI19_2014']),
 ('transverse_dunes','Great Sand Dunes',37.76,-105.54,['CO_SanLuisJuanMiguel_2020_D20','CO_ParkFremontCuster_2018_C21']),
 ('sand_sheets','Great Sand Dunes',37.68,-105.65,['CO_SanLuisJuanMiguel_2020_D20']),
 ('fault_block_mountains','Wasatch Front',40.64,-111.75,['UT_StateWide_2018_A18','UT_2023SaltLakeCo_C24']),
 ('badlands','Badlands SD',43.75,-102.37,['SD_BlackHills_D23','SD_Southwest_NRCS_SD_2018_D18']),
 ('playa','Bonneville Salt Flats',40.76,-113.89,['UT_GreatSaltLakeQL1_2016','UT_StateWide_2018_A18']),
 ('glacial_trough_lake','Seneca Lake slopes',42.55,-76.90,['NY_FingerLakes_2020_A20']),
 ('barrier_island','Assateague Island',38.14,-75.19,['MD_EasternShore_2019_D19']),
 ('tafoni_ridges','Valley of Fire sandstone',36.43,-114.52,['NV_ClarkCounty_2019_D19']),
 ('incised_meander_spurs','Horseshoe Bend',36.88,-111.51,['AZ_CentralCoconino_B22','AZ_GrandCanyonNP_2019_B19']),
 ('alluvial_fan','Owens Valley fans',36.68,-118.22,['CA_FEMAR9Southeast_D24','CA_CaliforniaGaps_B23']),
 ('sandy_beach','Outer Banks',35.75,-75.53,['NC_HurricaneFlorence_2020_D20','NC_Phase5_2018_A18']),
]
def sample(entry,out):
 name,label,lat,lon,projects=entry
 zone=int((lon+180)//6)+1
 src=osr.SpatialReference();src.ImportFromEPSG(4326);src.SetAxisMappingStrategy(osr.OAMS_TRADITIONAL_GIS_ORDER)
 dst=osr.SpatialReference();dst.ImportFromEPSG(26900+zone);dst.SetAxisMappingStrategy(osr.OAMS_TRADITIONAL_GIS_ORDER)
 x,y,_=osr.CoordinateTransformation(src,dst).TransformPoint(lon,lat)
 result=dict(profile=name,label=label,lat=lat,lon=lon,spacing_m=4,source_spacing_m=1,status='unavailable')
 for project in projects:
  # USGS project tile names denote 10km easting and top northing. Also
  # try the historical filename convention for the same project.
  for iy in [math.ceil(y/10000),math.floor(y/10000)]:
   ix=math.floor(x/10000)
   for stem in [f'USGS_1M_{zone}_x{ix}y{iy}',f'USGS_one_meter_x{ix}y{iy}']:
    url=f'https://prd-tnm.s3.amazonaws.com/StagedProducts/Elevation/1m/Projects/{project}/TIFF/{stem}_{project}.tif'
    try:
     with urllib.request.urlopen(urllib.request.Request(url,method='HEAD'),timeout=5) as r:
      if r.status!=200:continue
     ds=gdal.Open('/vsicurl/'+url)
     if ds is None:continue
     source_gt=ds.GetGeoTransform();assert .9<abs(source_gt[1])<1.1
     # Each sampled window is 256m across, two centers separated by 512m.
     windows=[]
     for role,off in [('train',-256),('audit',256)]:
      grid=gdal.Warp('',ds,format='MEM',dstSRS=f'EPSG:{26900+zone}',outputBounds=(x+off-128,y-128,x+off+128,y+128),width=64,height=64,resampleAlg=gdal.GRA_Average,dstNodata=float('nan'),outputType=gdal.GDT_Float32)
      a=np.asarray(grid.ReadAsArray(),dtype='<f4')
      if not np.isfinite(a).all():raise ValueError('incomplete grid')
      path=out/f'{name}__{role}.f32';path.write_bytes(a.tobytes())
      windows.append(dict(role=role,center_easting=x+off,center_northing=y,sha256=hashlib.sha256(a.tobytes()).hexdigest(),min_m=float(a.min()),max_m=float(a.max())))
     return dict(result,status='sampled',source_url=url,source_pixel_m=abs(source_gt[1]),crs=f'EPSG:{26900+zone}',windows=windows)
    except Exception:continue
 return result
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--out',required=True,type=pathlib.Path);a=p.parse_args();a.out.mkdir(parents=True,exist_ok=True)
 with concurrent.futures.ThreadPoolExecutor(max_workers=12) as t:
  rs=[]
  for r in t.map(lambda s:sample(s,a.out),sites):
   print(r['profile'],r['status'],flush=True);rs.append(r)
  (a.out/'samples.json').write_text(json.dumps(rs,indent=2)+'\n')
