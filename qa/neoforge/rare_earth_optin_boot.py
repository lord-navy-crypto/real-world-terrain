#!/usr/bin/env python3
"""Opt-in Rare Earth server boot plus actual saved-Anvil biome coverage proof."""
import gzip
import json
import os
import pathlib
import re
import signal
import subprocess
import threading
import time
from collections import Counter

from rcon_worldgen_smoke import Rcon
from realscale_headless_qa import iter_region_chunks, read_nbt

ROOT=pathlib.Path(__file__).resolve().parents[2]/"neoforge"
PROFILE=os.environ.get("REALSCALE_RARE_PROFILE","rare-earth")
if PROFILE != "rare-earth":
    raise SystemExit("Only the independent rare-earth profile is supported")
world_name="rare-earth-lab"
PRESET="realscale:tva_rare_earth_ecosystems_three_realms"
RARE_IDS=(
    "acidic_geothermal_mudflat",
    "congo_peat_swamp_forest",
    "geothermal_sulfur_basin",
    "limestone_island_scrub",
    "montane_mist_forest",
    "namib_fog_desert",
    "permafrost_fen",
    "serpentine_barrens",
    "socotra_dragonblood_woodland",
    "socotra_endemic_scrub",
    "steppe_saline_lake",
    "sundarbans_tidal_mangrove",
    "white_dune_lagoon",
)

# Every rare biome must opt into the actual biome-specific surface feature.
# Registration alone is insufficient: a configured/placed feature that is not
# attached to the biome generation settings will never run during worldgen.
worldgen_root=ROOT/"src/main/resources/data/realscale/worldgen"
surface_feature_id="realscale:rare_earth_surface"
for biome_id in RARE_IDS:
    biome_path=worldgen_root/"biome"/(biome_id+".json")
    biome_data=json.loads(biome_path.read_text(encoding="utf-8"))
    stages=biome_data.get("features",[])
    if len(stages)!=11 or surface_feature_id not in stages[10]:
        raise AssertionError("Rare Earth surface feature is not attached to TOP_LAYER_MODIFICATION for "+biome_id)
configured=json.loads((worldgen_root/"configured_feature"/"rare_earth_surface.json").read_text(encoding="utf-8"))
placed=json.loads((worldgen_root/"placed_feature"/"rare_earth_surface.json").read_text(encoding="utf-8"))
if configured.get("type")!=surface_feature_id or placed.get("feature")!=surface_feature_id:
    raise AssertionError("Rare Earth configured/placed feature chain is incomplete")
if not any(item.get("type")=="minecraft:biome" for item in placed.get("placement",[])):
    raise AssertionError("Rare Earth surface feature must be biome-filtered")
surface_java=(ROOT/"src/main/java/org/realscale/neoforge/RareEarthSurfaceFeature.java").read_text(encoding="utf-8")
missing_surface_cases=[biome_id for biome_id in RARE_IDS if ('case "'+biome_id+'"') not in surface_java]
if missing_surface_cases:
    raise AssertionError("Rare Earth surface feature has no explicit surface palette for: "+", ".join(missing_surface_cases))
print("RARE_EARTH_SURFACE_FEATURE_WIRING_PASS",len(RARE_IDS),flush=True)

for folder in ("run","run/server","run/gametestserver"):
    directory=ROOT/folder
    directory.mkdir(parents=True,exist_ok=True)
    (directory/"eula.txt").write_text("eula=true\n")
    (directory/"server.properties").write_text(
        "level-name="+world_name+"\n"
        "level-type="+PRESET+"\n"
        "level-seed=785312\n"
        "view-distance=3\n"
        "simulation-distance=3\n"
        "spawn-protection=0\n"
        "max-tick-time=-1\n"
        "online-mode=true\n"
        "enable-rcon=true\n"
        "rcon.password=realscale_ci_probe_only\n"
        "rcon.port=25575\n"
    )
p=subprocess.Popen(["gradle","--no-daemon","runServer","--stacktrace"],
    cwd=ROOT,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,
    text=True,bufsize=1,start_new_session=True)
log=[]
ready=threading.Event()
def drain():
    for line in p.stdout:
        log.append(line)
        if "Done (" in line and "For help" in line:
            ready.set()
t=threading.Thread(target=drain,daemon=True)
t.start()
located={}
generation_seconds={}
try:
    deadline=time.monotonic()+490
    while time.monotonic()<deadline and not ready.is_set() and p.poll() is None:
        time.sleep(1)
    if not ready.is_set():
        raise RuntimeError("Experimental Rare Earth server boot failed")
    rcon=Rcon(timeout=120)
    try:
        # Ask the actual biome source to locate each registered rare biome.
        # Then force-load the containing chunk so the biome palette is written
        # to Anvil; codec registration alone is not counted as habitat proof.
        search_origins=((0,0),(8192,0),(-8192,0),(0,8192),(0,-8192),
                        (8192,8192),(-8192,8192),(8192,-8192),(-8192,-8192))
        for biome_id in RARE_IDS:
            started=time.monotonic()
            reply=""
            matches=[]
            # Locate from above the biome source's surface-selection threshold.
            # If a climate family is absent near spawn, expand to adjacent
            # search centers instead of misclassifying it as unreachable.
            for center_x,center_z in search_origins:
                reply=rcon.send(
                    f"execute in minecraft:overworld positioned {center_x} 128 {center_z} "
                    f"run locate biome realscale:{biome_id}"
                )
                matches=re.findall(r"\[(-?\d+),\s*(-?\d+),\s*(-?\d+)\]",reply)
                if matches:
                    break
            if not matches:
                raise AssertionError("Biome source could not locate realscale:"+biome_id+
                                     " from any search center; last reply="+reply)
            x,y,z=(int(v) for v in matches[-1])
            located[biome_id]={"x":x,"y":y,"z":z,"reply":reply}
            force_reply=rcon.send(f"forceload add {x} {z}")
            if "Marked" not in force_reply and "already" not in force_reply.lower():
                raise AssertionError("Could not force-load located biome chunk for "+biome_id+": "+force_reply)
            # A force-load ACK is only a ticket. Wait for the real chunk load.
            deadline_chunk=time.monotonic()+150
            while time.monotonic()<deadline_chunk:
                probe=rcon.send(
                    f"execute in minecraft:overworld if loaded {x} {y} {z} run seed"
                )
                if "Seed:" in probe:
                    break
                time.sleep(2)
            else:
                raise TimeoutError("Located biome chunk did not finish generating: "+biome_id)
            generation_seconds[biome_id]=round(time.monotonic()-started,2)
            print("RARE_EARTH_BIOME_CHUNK_READY",biome_id,x,y,z,
                  generation_seconds[biome_id],flush=True)

        result=rcon.send("save-all flush")
        if "Saved" not in result:
            raise AssertionError("Minecraft did not acknowledge the world save: "+result)
        print("RARE_EARTH_RCON_SAVE_ACK",repr(result),flush=True)
        try:
            rcon.send("stop")
        except (EOFError,ConnectionResetError,BrokenPipeError):
            print("RARE_EARTH_RCON_STOP_DISCONNECTED",flush=True)
    finally:
        rcon.close()
    p.wait(timeout=100)
finally:
    if p.poll() is None:
        os.killpg(p.pid,signal.SIGINT)
        try:
            p.wait(timeout=15)
        except subprocess.TimeoutExpired:
            os.killpg(p.pid,signal.SIGKILL)
            p.wait()
    t.join(timeout=4)
    dest=ROOT/"build"/("rare-earth-optin-"+PROFILE+"-server.log")
    dest.parent.mkdir(parents=True,exist_ok=True)
    dest.write_text("".join(log))
    print("RARE_EARTH_LOG_TAIL:",dest.read_text()[-5000:],flush=True)

worlds=list((ROOT/"run").glob("**/"+world_name+"/level.dat"))
if not worlds:
    raise AssertionError("No persisted Rare Earth world")
world_dir=worlds[0].parent
level_bytes=gzip.decompress(worlds[0].read_bytes())
level_data=read_nbt(level_bytes).get("Data",{})
spawn_x=int(level_data.get("SpawnX",0))
spawn_y=int(level_data.get("SpawnY",-9999))
spawn_z=int(level_data.get("SpawnZ",0))
if spawn_y == -9999:
    raise AssertionError("Vanilla spawn was not initialized in the saved world")
if not (-64 < spawn_y < 2032):
    raise AssertionError("Persisted vanilla spawn is outside the Natural Automate generator height bounds: "+str((spawn_x,spawn_y,spawn_z)))
print("REALSCALE_VANILLA_SPAWN_PERSISTED",spawn_x,spawn_y,spawn_z,flush=True)

required=[b"realscale:rare_earth_biomes_v1", b"realscale:geo_wonders_opt_in",b"realscale:sky_ocean",
          b"realscale:grand_nether",b"realscale:grand_end"]
for expected in required:
    if expected not in level_bytes:
        raise AssertionError("Experimental source missing from persisted world: "+expected.decode())

regions=sorted(world_dir.glob("region/*.mca"))
if not regions:
    raise AssertionError("Experimental world has no persisted Anvil region files")
counts=Counter()
full_chunks=0
for region in regions:
    for chunk in iter_region_chunks(region):
        if chunk.get("Status")!="minecraft:full":
            continue
        full_chunks+=1
        for section in chunk.get("sections",[]):
            palette=section.get("biomes",{}).get("palette",[])
            counts.update(set(
                value for value in palette
                if isinstance(value,str) and value.startswith("realscale:")
            ))

missing=sorted("realscale:"+biome for biome in RARE_IDS if counts["realscale:"+biome]==0)
report={
    "purpose":"actual saved Anvil biome-palette coverage for the opt-in Rare Earth preset",
    "seed":785312,
    "full_chunks":full_chunks,
    "region_files":len(regions),
    "located_biomes":located,
    "generation_seconds_by_biome":generation_seconds,
    "biome_palette_sections":dict(sorted(counts.items())),
    "missing_rare_earth_biomes":missing,
    "spawn":{"x":spawn_x,"y":spawn_y,"z":spawn_z},
}
report_path=ROOT/"build"/"rare-earth-anvil-report.json"
report_path.write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
print("RARE_EARTH_ANVIL_REPORT",json.dumps(report,sort_keys=True),flush=True)
if missing:
    raise AssertionError("Rare Earth biomes were located but absent from saved Anvil palettes: "+", ".join(missing))
if full_chunks<len(RARE_IDS):
    raise AssertionError("Too few FULL chunks persisted to prove all Rare Earth biomes")
print("PASS: opt-in codecs, three-realm preset, vanilla spawn and all 13 actual saved Rare Earth biome palettes verified",
      PROFILE,worlds[0],len(regions),flush=True)
