"""Verify a real configured spawn search and the persisted world spawn."""
import gzip, re, sys
from pathlib import Path
from realscale_headless_qa import read_nbt

sea=-1905 if sys.argv[1].endswith("extended") else 63
log=Path("build/rcon_distant_route_server.log").read_text()
matches=re.findall(r"REALSCALE_ALTITUDE_SPAWN requested=(\d+) target=(\d+) actual=(\d+) error=(\d+) x=(-?\d+) y=(-?\d+) z=(-?\d+) probes=(\d+) fullChunks=(\d+) safe=true preliminary=(\d+)",log)
assert matches,"Targeted spawn never selected a safe generated land point"
req,target,actual,error,x,y,z,probes,full,preliminary=map(int,matches[-1])
expected=int(sys.argv[2]) if len(sys.argv)>2 else 300
assert req==expected and target==min(expected,3800 if sea==-1905 else 1840)
assert actual==y-sea and error==abs(actual-target)
assert error<=64,(target,actual,error)
assert 0<probes<=24 and 0<full<=3 and 0<preliminary<=1024
for p in Path("run").glob("**/level.dat"):
    data=read_nbt(gzip.decompress(p.read_bytes()))["Data"]
    if (data.get("SpawnX"),data.get("SpawnY"),data.get("SpawnZ"))==(x,y,z):
        assert str(data.get("GameRules",{}).get("spawnRadius"))=="0"
        print(f"ALTITUDE_SPAWN_PERSISTED PASS target={target} actual={actual} error={error} probes={probes} fullChunks={full} preliminary={preliminary}")
        break
else:
    raise AssertionError("No persisted level.dat matches selected safe spawn")
