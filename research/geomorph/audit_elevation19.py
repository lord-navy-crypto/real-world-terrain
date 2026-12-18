"""Recheck the Test18 retained source windows and project their actual DSM
heights through the versioned Test19 curves. This is not a new DEM fit."""
import argparse, hashlib, json
from pathlib import Path
import numpy as np
p=argparse.ArgumentParser()
for k in ('train','audit','water-train','water-audit','fine','output'):
    p.add_argument('--'+k,type=Path,required=True)
a=p.parse_args()
here=Path(__file__).parent
def read(name): return json.loads((here/(name+'.json')).read_text())
def load(path,expected,kind):
    data=path.read_bytes()
    assert hashlib.sha256(data).hexdigest()==expected, path
    result=np.frombuffer(data,dtype=kind)
    assert result.size and np.isfinite(result).all(),path
    return result
def project(v,t,cap):
    h=np.maximum(v,0); d=np.maximum(-v,0); x=np.maximum(d-12,0)
    depth=np.where(d<=12,d,12+29*np.tanh(.99*x/29)+70*np.tanh(.01*x/70))
    return np.where(v<0,-depth,np.where(h<=t,h,t+(cap-t)*np.tanh((h-t)/(cap-t))))
def relief(v):return float(np.percentile(v,95)-np.percentile(v,5))
records={}
totals={'dsm':0,'missing_dsm':0,'water':0,'fine':0}
for row in read('calibration100_spatial_evidence')['profiles']:
    profile=row['profile']; rec={'profile':profile,'previous_decision':row['status'],'dsm':[],'water':0,'fine':0}
    for s in row['sites']:
        if s['status']!='sampled':
            totals['missing_dsm']+=1;continue
        root=a.train if s['phase']=='train' else a.audit
        v=load(root/(profile+'__'+s['role']+'.f32'),s['sample_sha256'],'<f4').astype(float)
        assert v.size==4096 and abs(v.min()-s['min_m'])<.001 and abs(v.max()-s['max_m'])<.001
        original=relief(v)
        entry={'phase':s['phase'],'role':s['role'],'sha256':s['sample_sha256'],'range_m':[round(float(v.min()),3),round(float(v.max()),3)],'source_relief_m':round(original,3)}
        for mode,t,cap in [('normal',1000,1840),('extended',2200,3800)]:
            m=project(v,t,cap)
            assert np.isfinite(m).all() and m.min()>=-111 and m.max()<=cap
            entry[mode+'_relief_ratio']=round(relief(m)/original,5) if original>0 else None
            entry[mode+'_changed_fraction']=round(float(np.mean(abs(m-v)>1e-6)),5)
        rec['dsm'].append(entry);totals['dsm']+=1
    assert rec['dsm'];records[profile]=rec
for name,root in [('surface_water_evidence',a.water_train),('surface_water_audit_evidence',a.water_audit)]:
    for s in read(name)['sites']:
        if s['status']!='sampled':continue
        v=load(root/(s['profile']+'__'+s['role']+'.u8'),s['sha256'],'u1')
        assert v.size==4096
        records[s['profile']]['water']+=1;totals['water']+=1
for r in read('calibration100_fine_evidence')['profiles']:
    for s in r.get('windows',[]):
        v=load(a.fine/(r['profile']+'__'+s['role']+'.f32'),s['sha256'],'<f4')
        assert abs(v.min()-s['min_m'])<.001 and abs(v.max()-s['max_m'])<.001
        records[r['profile']]['fine']+=1;totals['fine']+=1
assert len(records)==100
out={'schema':'elevation19_reprojection_v1','limits':'Retained samples only; DSM includes canopy/buildings and uses source vertical datum, not aligned to Minecraft water or newly surveyed bathymetry. Candidate analog labels unverified. No coefficients fitted here.','totals':totals,'profiles':list(records.values())}
a.output.write_text(json.dumps(out,separators=(',',':'))+'\n')
print(totals)
