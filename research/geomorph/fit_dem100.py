"""Train-only candidate selection; holdout gate. DSM morphometric screening, not geologic classification."""
import argparse, hashlib, json, math, pathlib
import numpy as np
p=argparse.ArgumentParser()
p.add_argument('--windows',type=pathlib.Path,required=True)
p.add_argument('--generated',type=pathlib.Path,required=True)
p.add_argument('--output',type=pathlib.Path,required=True)
a=p.parse_args()
here=pathlib.Path(__file__).parent
catalog=json.loads((here/'catalog.json').read_text())['profiles']
manifest=json.loads((here/'reference_sites_100.json').read_text())['profiles']
samples={(s['profile'],s['role']):s for s in json.loads((a.windows/'samples.json').read_text())}
names=['relief_p95_p05_m','slope_p50_deg','slope_p90_deg','rms_30m','rms_120m','rms_360m']
def metrics(path):
    z=np.fromfile(path,dtype='<f4').astype('float64').reshape(64,64)
    if not np.isfinite(z).all(): raise ValueError(path)
    y,x=np.gradient(z,30); slope=np.degrees(np.arctan(np.hypot(x,y)))
    return np.array([np.percentile(z,95)-np.percentile(z,5),*np.percentile(slope,[50,90]),
      *[np.sqrt((np.mean((z[k:]-z[:-k])**2)+np.mean((z[:,k:]-z[:,:-k])**2))/2) for k in [1,4,12]]])
floor=np.array([1,.1,.1,.25,.25,.25])
def err(pred,obs): return abs(np.log((pred+floor)/(obs+floor)))
def distance(s,t):
    x,y=map(math.radians,[s['lat'],t['lat']]);d=math.radians(t['lon']-s['lon'])
    return 6371*2*math.asin(min(1,math.sqrt(math.sin((y-x)/2)**2+math.cos(x)*math.cos(y)*math.sin(d/2)**2)))
def rounded(x): return np.round(x,5).tolist()
out=[]
for c,m in zip(catalog,manifest,strict=True):
    name=c['id']; assert m['profile']==name
    par=c['prototype_parameters']; base=(par['amplitude_m'],par['wavelength_m'])
    st=[dict(samples[name,r]) for r in ('train','holdout')]
    row=dict(profile=name,eligibility=m['eligibility'],sites=st,base=list(base),selected=list(base),status='insufficient_dem')
    if any(s['status']!='sampled' for s in st): out.append(row);continue
    obs=[]
    for s in st:
        path=a.windows/f'{name}__{s["role"]}.f32'
        assert hashlib.sha256(path.read_bytes()).hexdigest()==s['sample_sha256']
        obs.append(metrics(path));s['metrics']=rounded(obs[-1])
    bags={}
    for file in sorted(a.generated.glob(name+'__*.f32')):
        _,amp,wave,seed=file.stem.split('__')
        bags.setdefault((float(amp),float(wave)),{})[int(seed)]=metrics(file)
    assert all(set(b)=={0,1,2} for b in bags.values())
    preds={key:np.median(list(b.values()),axis=0) for key,b in bags.items()}
    assert base in preds
    scores={key:[float(err(p,o).mean()) for o in obs] for key,p in preds.items()}
    best=min(scores,key=lambda k:(scores[k][0],k!=base,k))
    b,t=scores[base],scores[best]
    row.update(candidate=list(best),base_loss=rounded(b),candidate_loss=rounded(t),
       base_metrics=rounded(preds[base]),candidate_metrics=rounded(preds[best]),
       distance_km=round(distance(*st),3),candidate_count=len(bags))
    if m['eligibility']!='macro_screen_only': reason='hydro_or_microterrain_needed'
    elif min(st[0]['flat_fraction'],st[1]['flat_fraction'])>.6 or max(s['flat_fraction'] for s in st)>.6: reason='flat_dsm_or_water'
    elif min(base[1],best[1])<180: reason='subgrid_resolution'
    elif row['distance_km']<30: reason='insufficient_geographic_separation'
    elif best==base:reason='baseline_train_best'
    elif t[0]>b[0]*.85 or t[1]>b[1]*.85:reason='holdout_or_training_gain_below_15pct'
    elif max(t)>.65 or max(max(err(preds[best],o)) for o in obs)>1.4:reason='absolute_holdout_error_too_high'
    else:reason='provisional_screen_pass';row['selected']=list(best)
    row['status']=reason;out.append(row)
result=dict(schema='geomorph_dem100_screen_v1',dataset='Copernicus GLO-30 DSM',metric_names=names,
    methodology='2 manually selected candidate analogs per landform; 3 orientations/seeds per actual Java shape; median metrics; train chooses; held-out site gates. Not field-mapped or production validation. Absolute height/shape classification, climate placement, water and subgrid details not validated.',
    thresholds={'minimum_gain_both':.15,'minimum_site_separation_km':30,'max_both_mean_log_error':.65,'max_individual_log_error':1.4,'min_wavelength_m':180},profiles=out)
a.output.write_text(json.dumps(result,separators=(',',':'))+'\n')
from collections import Counter
print(Counter(r['status'] for r in out))
for r in out:
    if r['status']=='provisional_screen_pass': print(r['profile'],r['base'],r['selected'],r['base_loss'],r['candidate_loss'])
