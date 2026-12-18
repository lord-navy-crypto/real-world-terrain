"""Wide five-realization screen vs Test 17, with new untouched spatial audit windows.
Training: the two Test 17 locations. Audit: non-overlapping nearby offsets.
No physical validation of hydrography, feature labels or sub-grid morphology."""
import argparse,hashlib,json,pathlib,math
from collections import Counter
import numpy as np
p=argparse.ArgumentParser()
for n in ['original','audit','generated','output']:p.add_argument('--'+n,type=pathlib.Path,required=True)
a=p.parse_args();here=pathlib.Path(__file__).parent
old=json.loads((here/'calibration100_evidence.json').read_text())['profiles']
manifest=json.loads((here/'reference_sites_100.json').read_text())['profiles']
samplemaps=[{(s['profile'],s['role']):s for s in json.loads((d/'samples.json').read_text())} for d in [a.original,a.audit]]
metric_names=['relief_p95_p05_m','slope_p50_deg','slope_p90_deg','rms_30m','rms_120m','rms_360m']
floor=np.array([1,.1,.1,.25,.25,.25])
def metrics(path):
    z=np.fromfile(path,dtype='<f4').astype('float64').reshape(64,64)
    if not np.isfinite(z).all():raise ValueError(path)
    y,x=np.gradient(z,30);slope=np.degrees(np.arctan(np.hypot(x,y)))
    return np.array([np.percentile(z,95)-np.percentile(z,5),*np.percentile(slope,[50,90]),
      *[np.sqrt((np.mean((z[k:]-z[:-k])**2)+np.mean((z[:,k:]-z[:,:-k])**2))/2) for k in [1,4,12]]])
def errors(pred,obs):return abs(np.log((pred+floor)/(obs+floor)))
def rnd(x):return np.round(x,5).tolist()
def km(s,t):
 x,y=map(math.radians,[s['lat'],t['lat']]);d=math.radians(t['lon']-s['lon'])
 return 6371*2*math.asin(min(1,math.sqrt(math.sin((y-x)/2)**2+math.cos(x)*math.cos(y)*math.sin(d/2)**2)))
out=[]
for prev,m in zip(old,manifest,strict=True):
 name=prev['profile'];assert name==m['profile'];base=tuple(prev['selected']);sites=[];obs=[]
 for phase,d,sm in zip(['train','audit'],[a.original,a.audit],samplemaps):
  for role in ['train','holdout']:
   s=dict(sm[name,role]);s['phase']=phase
   if s['status']=='sampled':
    path=d/f'{name}__{role}.f32'
    assert hashlib.sha256(path.read_bytes()).hexdigest()==s['sample_sha256']
    v=metrics(path);s['metrics']=rnd(v)
    if s['flat_fraction']>.6:s['quality']='flat_or_water'
    else:s['quality']='usable'
    obs.append(v)
   else:s['quality']='unavailable';obs.append(None)
   sites.append(s)
 row=dict(profile=name,eligibility=m['eligibility'],sites=sites,base=list(base),selected=list(base),status='insufficient_usable_windows')
 bags={}
 for file in sorted(a.generated.glob(name+'__*.f32')):
  _,amp,wave,seed=file.stem.split('__')
  bags.setdefault((float(amp),float(wave)),{})[int(seed)]=metrics(file)
 assert all(set(b)==set(range(5)) for b in bags.values())
 preds={key:np.median(list(b.values()),axis=0) for key,b in bags.items()}
 # Exact binary representations from Java and JSON may differ at roundoff.
 base=min(preds,key=lambda k:sum(abs(x-y) for x,y in zip(k,base)))
 assert np.allclose(base,prev['selected'],rtol=1e-12,atol=1e-12)
 row['candidate_count']=len(bags)
 usable=[i for i,s in enumerate(sites) if s['quality']=='usable']
 train=[i for i in usable if i<2];audit=[i for i in usable if i>=2]
 # No train or audit location can overlap within a profile.
 disjoint=all(km(sites[i],sites[j])>2.8 for i in train for j in audit)
 row['spatial_disjoint']=disjoint
 if train and audit:
  scores={k:{i:float(errors(v,obs[i]).mean()) for i in usable} for k,v in preds.items()}
  # Optimizer may see only training windows; minimize mean plus worst-site penalty.
  def objective(k):
   vals=[scores[k][i] for i in train]
   penalty=.025*(abs(math.log(k[0]/base[0]))+abs(math.log(k[1]/base[1])))
   return np.mean(vals)+.25*max(vals)+penalty
  best=min(scores,key=lambda k:(objective(k),k!=base,k))
  b=np.array([scores[base][i] for i in train+audit]);t=np.array([scores[best][i] for i in train+audit])
  n=len(train);row.update(candidate=list(best),base_loss=rnd(b),candidate_loss=rnd(t),usable_indices=train+audit,
    base_metrics=rnd(preds[base]),candidate_metrics=rnd(preds[best]))
  if m['eligibility']!='macro_screen_only':reason='hydro_or_microterrain_needed'
  elif len(train)!=2 or len(audit)!=2 or not disjoint:reason='insufficient_usable_windows'
  elif min(base[1],best[1])<180:reason='subgrid_resolution'
  elif best==base:reason='baseline_train_best'
  elif t[:n].mean()>b[:n].mean()*.90 or t[n:].mean()>b[n:].mean()*.90:reason='gain_below_10pct'
  elif any(t>b*1.10+.035):reason='individual_site_regression'
  elif t[n:].mean()>.8 or max(max(errors(preds[best],obs[i])) for i in audit)>1.8:reason='absolute_audit_error_too_high'
  else:reason='provisional_spatial_pass';row['selected']=list(best)
  row['status']=reason
 out.append(row)
result=dict(schema='geomorph_spatial100_v2',dataset='Copernicus GLO-30 DSM',metric_names=metric_names,
 methodology='Original 2 windows now training; new shifted spatial windows audit (nonoverlap, nearby, not independent regions). Five randomized shape realizations and runtime-like jitter per candidate. No hydro/micro validation. Select on train only; audit gates; 10% gains both means, at most 10% + .035 individual regression, audit mean <= .8, individual metric log residual <=1.8.',
 profiles=out)
a.output.write_text(json.dumps(result,separators=(',',':'))+'\n')
print(Counter(r['status'] for r in out))
for r in out:
 if r['status']=='provisional_spatial_pass':print(r['profile'],r['base'],r['selected'],r['base_loss'],r['candidate_loss'])
