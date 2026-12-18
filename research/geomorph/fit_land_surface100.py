"""Dry-land morphometry screen with independently observed JRC water masks.
Does not fit water topology, channel connectivity, bathymetry, or seasonal water."""
import argparse,json,pathlib,hashlib
import numpy as np
p=argparse.ArgumentParser()
for n in ['original','audit','water-original','water-audit','generated','output']:p.add_argument('--'+n,type=pathlib.Path,required=True)
a=p.parse_args();here=pathlib.Path(__file__).parent
spatial={r['profile']:r for r in json.loads((here/'calibration100_spatial_evidence.json').read_text())['profiles']}
masks=[{(r['profile'],r['role']):r for r in json.loads((here/f).read_text())['sites']} for f in ['surface_water_evidence.json','surface_water_audit_evidence.json']]
floor=np.array([1,.1,.1,.25,.25,.25])
def metrics(z,mask):
 if mask.mean()<.45:return None
 y,x=np.gradient(z,30);slope=np.degrees(np.arctan(np.hypot(x,y)))
 good=mask[1:-1,1:-1]&mask[2:,1:-1]&mask[:-2,1:-1]&mask[1:-1,2:]&mask[1:-1,:-2]
 if good.sum()<256:return None
 out=[np.percentile(z[mask],95)-np.percentile(z[mask],5),*np.percentile(slope[1:-1,1:-1][good],[50,90])]
 for k in [1,4,12]:
  gx=mask[:,k:]&mask[:,:-k];gy=mask[k:]&mask[:-k]
  if gx.sum()<128 or gy.sum()<128:return None
  out.append(np.sqrt((np.mean((z[:,k:]-z[:,:-k])[gx]**2)+np.mean((z[k:]-z[:-k])[gy]**2))/2))
 return np.array(out)
def err(p,o):return abs(np.log((p+floor)/(o+floor)))
def rnd(x):return np.round(x,5).tolist()
rows=[]
for name in sorted({k[0] for k in masks[0]}):
 r=spatial[name];base=r['base'];row=dict(profile=name,base=base,selected=r['selected'],status='insufficient_land_data',sites=[])
 if r['status']=='provisional_spatial_pass':row['status']='already_macro_pass';rows.append(row);continue
 obs=[];ok=True
 for phase,(d,w,ms) in enumerate(zip([a.original,a.audit],[a.water_original,a.water_audit],masks)):
  for role in ['train','holdout']:
   site=r['sites'][phase*2+int(role=='holdout')];water=ms[name,role]
   sr=dict(phase=['train','audit'][phase],role=role,dem_status=site['status'],water_status=water['status'])
   row['sites'].append(sr)
   if site['status']!='sampled' or water['status']!='sampled':ok=False;continue
   f=d/f'{name}__{role}.f32';g=w/f'{name}__{role}.u8'
   assert hashlib.sha256(f.read_bytes()).hexdigest()==site['sample_sha256']
   assert hashlib.sha256(g.read_bytes()).hexdigest()==water['sha256']
   z=np.fromfile(f,dtype='<f4').astype(float).reshape(64,64);watergrid=np.fromfile(g,dtype=np.uint8).reshape(64,64)
   mask=watergrid<10
   sr.update(dem_sha256=site['sample_sha256'],water_sha256=water['sha256'],dry_fraction=float(mask.mean()))
   v=metrics(z,mask)
   if v is None:ok=False;continue
   sr['metrics']=rnd(v);obs.append(v)
 if not ok or len(obs)!=4:rows.append(row);continue
 if not r['spatial_disjoint']:row['status']='insufficient_spatial_disjoint';rows.append(row);continue
 bags={}
 for f in sorted(a.generated.glob(name+'__*.f32')):
  _,amp,wave,seed=f.stem.split('__')
  z=np.fromfile(f,dtype='<f4').astype(float).reshape(64,64)
  bags.setdefault((float(amp),float(wave)),{})[int(seed)]=metrics(z,np.ones((64,64),dtype=bool))
 assert all(set(b)==set(range(5)) for b in bags.values())
 preds={key:np.median(list(b.values()),axis=0) for key,b in bags.items()}
 base=min(preds,key=lambda k:sum(abs(x-y) for x,y in zip(k,base)));assert np.allclose(base,r['base'],rtol=1e-12,atol=1e-12)
 scores={k:np.array([err(v,o).mean() for o in obs]) for k,v in preds.items()}
 def objective(k):return scores[k][:2].mean()+.25*max(scores[k][:2])+.025*(abs(np.log(k[0]/base[0]))+abs(np.log(k[1]/base[1])))
 best=min(scores,key=lambda k:(objective(k),k!=base,k));b,t=scores[base],scores[best]
 row.update(candidate=list(best),base_loss=rnd(b),candidate_loss=rnd(t),candidate_count=len(bags))
 if min(base[1],best[1])<180:reason='subgrid_resolution'
 elif best==base:reason='baseline_best'
 elif t[:2].mean()>b[:2].mean()*.85 or t[2:].mean()>b[2:].mean()*.85:reason='gain_below_15pct'
 elif any(t>b*1.1+.035):reason='individual_site_regression'
 elif t[2:].mean()>.65 or max(max(err(preds[best],o)) for o in obs[2:])>1.4:reason='absolute_error_high'
 else:reason='provisional_dry_land_pass';row['selected']=list(best)
 row['status']=reason;rows.append(row)
a.output.write_text(json.dumps(dict(schema='geomorph_dry_land_screen_v1',scope='JRC historic occurrence <10% and >=45% land sample coverage. Only land height statistics; water topology and below-water relief not fitted. Two existing training locations and two nearby independent spatial windows, five Java realizations. 15% gain both means required.',profiles=rows),separators=(',',':'))+'\n')
from collections import Counter
print(Counter(r['status'] for r in rows))
for r in rows:
 if r['status']=='provisional_dry_land_pass':print(r['profile'],r['base'],r['selected'],r['base_loss'],r['candidate_loss'])
