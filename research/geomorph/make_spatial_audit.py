"""Build deterministic spatially disjoint audit windows near both original analogs.
These are nearby spatial checks, not independent geomorphic regions."""
import json, math, pathlib, hashlib
p=pathlib.Path(__file__).parent
m=json.loads((p/'reference_sites_100.json').read_text())
# Correct obviously offshore or shared coordinates for selected land targets.
# Approximate analog locations, not mapped landform boundaries.
repair={('barchan_dunes','holdout'):(-14.87,-75.57),('marine_terraces','train'):(36.96,-122.06),
('pingo','train'):(69.42,-133.04),('meander_bedrock','train'):(37.17,-109.92)}
for v in m['profiles']:
 for s in v['sites']:
  lat,lon=repair.get((v['profile'],s['role']),(s['lat'],s['lon']))
  # Shift by 3.5 km; 1.92 km original squares cannot overlap.
  h=int(hashlib.sha256((v['profile']+s['role']).encode()).hexdigest()[:8],16)
  az=2*math.pi*(h/2**32)
  s['lat']=round(lat+3.5/111.2*math.cos(az),6)
  s['lon']=round(lon+3.5/(111.2*max(.1,math.cos(math.radians(lat))))*math.sin(az),6)
  s['label']+=' (spatial audit offset)'
  s['label_status']='nearby_candidate_analog_not_field_mapped'
m['schema']='geomorph-spatial-audit-v1'
m['scope']='Two new spatial-offset windows per profile, centered about 3.5 km from original sites; approximate analog labels, not independent geological regions.'
(p/'spatial_audit_sites_100.json').write_text(json.dumps(m,indent=2)+'\n')
