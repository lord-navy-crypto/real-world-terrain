"""Fit micro-relief only, from actual USGS 1m samples resampled to 4m.
The two nearby 256m windows are spatial pilot checks, not regional validation."""
import argparse,hashlib,json,pathlib
import numpy as np
p=argparse.ArgumentParser()
for n in ['windows','generated','output']:p.add_argument('--'+n,type=pathlib.Path,required=True)
a=p.parse_args();here=pathlib.Path(__file__).parent
catalog={r['id']:r['prototype_parameters'] for r in json.loads((here/'catalog.json').read_text())['profiles']}
rows=json.loads((a.windows/'samples.json').read_text())
# Detail second differences eliminate constant gradients, not all macro curvature.
def metrics(path):
 z=np.fromfile(path,dtype='<f4').astype(float).reshape(64,64)
 assert np.isfinite(z).all()
 return np.array([np.sqrt((np.mean((z[2*k:]-2*z[k:-k]+z[:-2*k])**2)+np.mean((z[:,2*k:]-2*z[:,k:-k]+z[:,:-2*k])**2))/2) for k in [1,2,4,8]])
def loss(p,o):return abs(np.log((p+.03)/(o+.03)))
def rnd(x):return np.round(x,5).tolist()
for r in rows:
 name=r['profile'];c=catalog[name]
 base=(c['micro_amplitude_m'],c['micro_wavelength_m'])
 r['base']=list(base);r['selected']=list(base)
 if r['status']!='sampled':continue
 obs=[]
 for s in r['windows']:
  path=a.windows/f'{name}__{s["role"]}.f32';assert hashlib.sha256(path.read_bytes()).hexdigest()==s['sha256']
  obs.append(metrics(path));s['detail_metrics']=rnd(obs[-1])
 bags={}
 for f in sorted(a.generated.glob(name+'__*.f32')):
  _,amp,wave,seed=f.stem.split('__');bags.setdefault((float(amp),float(wave)),{})[int(seed)]=metrics(f)
 assert all(set(b)==set(range(5)) for b in bags.values())
 preds={key:np.median(list(b.values()),axis=0) for key,b in bags.items()}
 base=min(preds,key=lambda k:sum(abs(x-y) for x,y in zip(k,base)));assert np.allclose(base,r['base'],rtol=1e-12,atol=1e-12)
 scores={key:[float(loss(v,o).mean()) for o in obs] for key,v in preds.items()}
 best=min(scores,key=lambda k:(scores[k][0]+.015*abs(np.log(k[0]/base[0])),k!=base,k))
 b,t=scores[base],scores[best]
 r.update(candidate=list(best),base_loss=rnd(b),candidate_loss=rnd(t),candidate_count=len(bags),base_metrics=rnd(preds[base]),candidate_metrics=rnd(preds[best]))
 if best==base:r['decision']='baseline_best'
 elif t[0]>b[0]*.85 or t[1]>b[1]*.85:r['decision']='gain_below_15pct'
 elif max(t)>.65 or max(max(loss(preds[best],o)) for o in obs)>1.4:r['decision']='absolute_error_high'
 else:r['decision']='provisional_fine_pass';r['selected']=list(best)
a.output.write_text(json.dumps(dict(schema='geomorph_fine_pilot_v1',dataset='USGS 3DEP project 1m bare-earth DEM, aggregated to 4m',metric_names=['rms_second_difference_4m','rms_second_difference_8m','rms_second_difference_16m','rms_second_difference_32m'],scope='two windows 512m apart, selected via training only; five actual Java realizations with jitter; no micro-landform classification or hydrology validation.',profiles=rows),separators=(',',':'))+'\n')
for r in rows:print(r['profile'],r['status'],r.get('decision'),r['base'],r.get('selected'),r.get('base_loss'),r.get('candidate_loss'))
