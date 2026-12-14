#!/usr/bin/env python3
"""Real-world compatibility fixture: external biome IDs, structure and dimension.

Synthetic datapack (not a claim of any specific third-party mod passing):
use unchanged registered biome holders, standard biome tags, a standard
structure set, and a separately registered dimension. Test each public preset.
"""
import gzip, json, os, pathlib, re, signal, subprocess, threading, time
from rcon_worldgen_smoke import Rcon, await_full_chunk
from realscale_headless_qa import iter_region_chunks

ROOT=pathlib.Path(__file__).resolve().parents[2]/"neoforge"
PRESET=os.environ.get("REALSCALE_COMPAT_PRESET","realscale:natural_automate_three_realms")
assert PRESET in ("realscale:natural_automate_three_realms","realscale:extended_terrain")
WORLD="compat-world-"+PRESET.split(":")[1]
NS="compat_probe"

def write(pack,name,value):
    p=pack/name;p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(json.dumps(value,indent=2)+"\n")

def fixture(pack):
    write(pack,"pack.mcmeta",{"pack":{"pack_format":48,"description":"RealScale external compatibility proof fixture"}})
    biome_dir=ROOT/"src/main/resources/data/realscale/worldgen/biome"
    for kind,original in (("woodland","woodland_meadow"),("cavern","damp_limestone_caverns")):
        write(pack,f"data/{NS}/worldgen/biome/{kind}.json",json.loads((biome_dir/(original+".json")).read_text()))
    write(pack,"data/minecraft/tags/worldgen/biome/is_overworld.json",
          {"replace":False,"values":[f"{NS}:woodland",f"{NS}:cavern"]})
    for tag in ("woodland","plains","dark_forest","taiga","mountain","cherry","lush_caves","dripstone_caves"):
        key="cavern" if tag.endswith("caves") else "woodland"
        write(pack,f"data/realscale/tags/worldgen/biome/compat/{tag}.json",
              {"replace":False,"values":[f"{NS}:{key}"]})
    write(pack,f"data/{NS}/worldgen/structure/probe_igloo.json",
        {"type":"minecraft:igloo","biomes":f"{NS}:woodland","step":"surface_structures",
         "spawn_overrides":{},"terrain_adaptation":"none"})
    write(pack,f"data/{NS}/worldgen/structure_set/probe_igloos.json",
        {"structures":[{"structure":f"{NS}:probe_igloo","weight":1}],
         "placement":{"type":"minecraft:random_spread","spacing":8,"separation":2,"salt":192785}})
    write(pack,f"data/{NS}/dimension/probe.json",
        {"type":"minecraft:overworld","generator":{"type":"minecraft:flat","settings":{
            "biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},
            {"block":"minecraft:grass_block","height":1}],"structure_overrides":[],"lakes":False,"features":False}}})

for folder in ("run","run/server","run/gametestserver"):
    path=ROOT/folder;path.mkdir(parents=True,exist_ok=True)
    fixture(path/WORLD/"datapacks/compat-fixture")
    (path/"eula.txt").write_text("eula=true\n")
    (path/"server.properties").write_text(
        f"level-name={WORLD}\nlevel-type={PRESET}\nlevel-seed=42\n"
        "initial-enabled-packs=vanilla,file/compat-fixture\n"
        "spawn-chunk-radius=0\nspawn-protection=0\nview-distance=3\nsimulation-distance=3\n"
        "max-players=1\nmax-tick-time=-1\nonline-mode=true\nserver-ip=127.0.0.1\n"
        "enable-rcon=true\nrcon.port=25575\nrcon.password=realscale_ci_probe_only\n")

p=subprocess.Popen(["gradle","--no-daemon","runServer","--stacktrace"],cwd=ROOT,
                    stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,
                    text=True,bufsize=1,start_new_session=True)
ready=threading.Event();log=[]
def read_log():
    for line in p.stdout:
        log.append(line)
        if "Done (" in line and "For help" in line:ready.set()
reader=threading.Thread(target=read_log,daemon=True);reader.start()
targets={}
def locate(rcon,command,kind):
    reply=rcon.send(command)
    match=re.search(r"\[(-?\d+)\s*,\s*(-?\d+|~)\s*,\s*(-?\d+)\]",reply)
    if not match:raise RuntimeError("Could not locate "+kind+": "+reply)
    x,z=int(match[1]),int(match[3])
    chunk=(x//16,z//16)
    if chunk not in targets.values():rcon.send(f"forceload add {x} {z}")
    targets[kind]=chunk
    await_full_chunk(rcon,x,z,timeout_seconds=360)
    return x,z
try:
    deadline=time.monotonic()+900
    while time.monotonic()<deadline and p.poll() is None and not ready.is_set():time.sleep(1)
    if not ready.is_set():raise RuntimeError("Fixture server failed startup")
    rcon=None
    for i in range(20):
        try:rcon=Rcon(timeout=420);break
        except (OSError,ConnectionError,TimeoutError):time.sleep(1)
    if rcon is None:raise RuntimeError("RCON unavailable")
    try:
        dimension_reply=rcon.send(f"execute in {NS}:probe run seed")
        if "seed" not in dimension_reply.lower():raise RuntimeError("External dimension not queryable")
        x,z=locate(rcon,f"locate biome {NS}:woodland","woodland")
        sea=-1905 if PRESET.endswith("extended_terrain") else 63
        locate(rcon,f"execute positioned {x} {sea} {z} run locate structure {NS}:probe_igloo","structure")
        locate(rcon,f"execute positioned {x} {sea} {z} run locate biome {NS}:cavern","cavern")
        rcon.send("save-all flush")
        try:rcon.send("stop")
        except (EOFError,ConnectionResetError,BrokenPipeError):pass
    finally:rcon.close()
    p.wait(timeout=95)
finally:
    if p.poll() is None:
        os.killpg(p.pid,signal.SIGINT)
        try:p.wait(timeout=20)
        except subprocess.TimeoutExpired:
            os.killpg(p.pid,signal.SIGKILL);p.wait()
    reader.join(timeout=4)
    (ROOT/"build").mkdir(exist_ok=True)
    (ROOT/"build/compat-fixture-server.log").write_text("".join(log))
    print("COMPAT_SERVER_LOG_TAIL", "".join(log)[-7000:],flush=True)
worlds=list((ROOT/"run").glob("**/"+WORLD+"/level.dat"))
assert worlds,"No actual saved world for compatibility test"
world=worlds[0].parent
raw=gzip.decompress(worlds[0].read_bytes())
assert b"realscale:compatibility" in raw,"Shared source not persisted"
assert b"compat_probe:probe" in raw,"External dimension not persisted"
persisted={}
sky=0
for region in (world/"region").glob("*.mca"):
    for chunk in iter_region_chunks(region):
        if chunk.get("Status")!="minecraft:full":continue
        pos=(chunk.get("xPos"),chunk.get("zPos"))
        biomes={b for section in chunk.get("sections",[]) for b in section.get("biomes",{}).get("palette",[])}
        sky+=int("realscale:sky_blossom_isles" in biomes)
        starts=chunk.get("structures",{}).get("starts",{})
        persisted[pos]=(biomes,starts)
for k in ("woodland","cavern"):
    assert targets[k] in persisted,f"Missing FULL saved target {k}"
    assert f"{NS}:{k}" in persisted[targets[k]][0],f"Fixture {k} missing from saved biome palette"
assert targets["structure"] in persisted,"Missing FULL saved structure target"
starts=persisted[targets["structure"]][1]
assert starts.get(f"{NS}:probe_igloo",{}).get("id") not in (None,"INVALID"),"External structure did not generate"
assert sky==0,"Sky islands leaked into public preset"
report={"preset":PRESET,"targets":targets,"verified_external_surface_biome":True,
        "verified_external_cave_biome":True,"verified_external_structure_start":True,
        "verified_external_dimension":True,"sky_biome_chunks":sky}
(ROOT/"build/compat-fixture-report.json").write_text(json.dumps(report,indent=2)+"\n")
print("REALSCALE_COMPAT_FIXTURE_PASS",report,flush=True)
