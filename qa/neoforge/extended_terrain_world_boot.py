#!/usr/bin/env python3
"""Boot the actual Extended Terrain profile and audit persisted sea-relative sections."""
from __future__ import annotations
import gzip
import hashlib
import json
import os
import pathlib
import signal
import subprocess
import threading
import time

from rcon_worldgen_smoke import Rcon, await_full_chunk
from realscale_headless_qa import iter_region_chunks

ROOT=pathlib.Path(__file__).resolve().parents[2]/"neoforge"
SEED=int(os.environ.get("REALSCALE_EXTENDED_SEED","42"))
REFERENCE=os.environ.get("REALSCALE_EXTENDED_REFERENCE","false").lower() in ("1","true","yes")
SKY_CELL=os.environ.get("REALSCALE_EXTENDED_SKY_CELL","false").lower() in ("1","true","yes") and not REFERENCE
WORLD="extended-terrain-"+str(SEED)+("-reference" if REFERENCE else "-sky-cell" if SKY_CELL else "-optimized")
PRESET="realscale:extended_terrain"
TARGET_X,TARGET_Z=384,384
SEA_LEVEL=-1905

for folder in ("run","run/server","run/gametestserver"):
    p=ROOT/folder
    p.mkdir(parents=True,exist_ok=True)
    (p/"eula.txt").write_text("eula=true\n")
    (p/"server.properties").write_text(
        f"level-name={WORLD}\n"
        f"level-type={PRESET}\n"
        f"level-seed={SEED}\n"
        "spawn-chunk-radius=0\n"
        "spawn-protection=0\n"
        "view-distance=3\n"
        "simulation-distance=3\n"
        "max-players=1\n"
        "max-tick-time=-1\n"
        "online-mode=true\n"
        "server-ip=127.0.0.1\n"
        "enable-rcon=true\n"
        "rcon.port=25575\n"
        "rcon.password=realscale_ci_probe_only\n"
    )

env=os.environ.copy()
env["JAVA_TOOL_OPTIONS"]=(env.get("JAVA_TOOL_OPTIONS","")+" -Drealscale.density.profile=true").strip()
if REFERENCE: env["JAVA_TOOL_OPTIONS"] += " -Drealscale.extended.referenceNoise=true"
if SKY_CELL: env["JAVA_TOOL_OPTIONS"] += " -Drealscale.extended.skyCellFastPath=true"
started_at=time.monotonic()
timings={}
p=subprocess.Popen(["gradle","--no-daemon","runServer","--stacktrace"],
                   cwd=ROOT,env=env,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,
                   stderr=subprocess.STDOUT,text=True,bufsize=1,
                   start_new_session=True)
log=[]
ready=threading.Event()
def read_lines():
    for line in p.stdout:
        log.append(line)
        if "Done (" in line and "For help" in line:
            ready.set()
reader=threading.Thread(target=read_lines,daemon=True)
reader.start()
error=None
try:
    deadline=time.monotonic()+900
    while time.monotonic()<deadline and p.poll() is None and not ready.is_set():
        time.sleep(1)
    if not ready.is_set():
        raise RuntimeError("Extended Terrain NeoForge did not finish startup")
    timings["startup_seconds"]=round(time.monotonic()-started_at,3)
    rcon=None
    for attempt in range(20):
        try:
            rcon=Rcon(timeout=360)
            break
        except (OSError,ConnectionError,TimeoutError):
            time.sleep(1)
    if rcon is None:
        raise RuntimeError("Extended Terrain local server RCON unavailable")
    try:
        chunk_start=time.monotonic()
        reply=rcon.send(f"forceload add {TARGET_X} {TARGET_Z}")
        print("EXTENDED_FORCELOAD_ACK",repr(reply),flush=True)
        await_full_chunk(rcon,TARGET_X,TARGET_Z,timeout_seconds=320)
        timings["target_full_seconds"]=round(time.monotonic()-chunk_start,3)
        save_start=time.monotonic()
        saved=rcon.send("save-all flush")
        timings["save_flush_seconds"]=round(time.monotonic()-save_start,3)
        print("EXTENDED_SAVE_ACK",repr(saved),flush=True)
        if "Saved" not in saved and "saved" not in saved:
            raise RuntimeError("Minecraft did not acknowledge saved chunks")
        try:rcon.send("stop")
        except (EOFError,ConnectionResetError,BrokenPipeError):
            pass
    finally:rcon.close()
    try:p.wait(timeout=95)
    except subprocess.TimeoutExpired:
        raise RuntimeError("Extended Terrain server did not stop after save")
except BaseException as exc:
    error=repr(exc)
finally:
    if p.poll() is None:
        os.killpg(p.pid,signal.SIGINT)
        try:p.wait(timeout=20)
        except subprocess.TimeoutExpired:
            os.killpg(p.pid,signal.SIGKILL)
            p.wait()
    reader.join(timeout=4)
    logfile=ROOT/"build/extended-terrain-server.log"
    logfile.parent.mkdir(exist_ok=True,parents=True)
    logfile.write_text("".join(log),encoding="utf-8")
    print("EXTENDED_SERVER_READY",ready.is_set(),"TAIL:",logfile.read_text()[-9000:],flush=True)
if error is not None:
    raise RuntimeError(error)

worlds=list((ROOT/"run").glob("**/"+WORLD+"/level.dat"))
if not worlds:
    raise RuntimeError("Extended Terrain world has no saved level.dat")
saved_world=worlds[0].parent
raw=gzip.decompress(worlds[0].read_bytes())
for expected in (b"realscale:extended_terrain",
                 b"realscale:grand_nether",b"realscale:grand_end"):
    if expected not in raw:
        raise AssertionError("Persisted level.dat lacks generator ID "+expected.decode())

target_chunk=(TARGET_X//16,TARGET_Z//16)
found=False
full_count=0
bottom_bedrock=0
buried_air=0
mining_ore=0
above_sea_rock=0
sky_biome=0
section_min,section_max=999,-999
nonair_sections=0
all_air_sections=0
target_encoding_sha256=None
regions=list((saved_world/"region").glob("r.*.*.mca"))
for region in regions:
    for chunk in iter_region_chunks(region):
        if chunk.get("Status")!="minecraft:full":
            continue
        full_count+=1
        for section in chunk.get("sections",[]):
            y=section.get("Y")
            if not isinstance(y,int): continue
            names={item.get("Name") for item in section.get("block_states",{}).get("palette",[]) if isinstance(item,dict)}
            if names:
                if names <= {"minecraft:air","minecraft:cave_air","minecraft:void_air"}:all_air_sections+=1
                else:nonair_sections+=1
                section_min=min(section_min,y);section_max=max(section_max,y)
                if y==-127 and "minecraft:bedrock" in names: bottom_bedrock+=1
                if y*16+15 < SEA_LEVEL and ("minecraft:air" in names or "minecraft:cave_air" in names) and names.intersection({"minecraft:stone","minecraft:deepslate"}): buried_air+=1
                if y*16 < SEA_LEVEL+64 and any(n and n.endswith("_ore") for n in names): mining_ore+=1
                if y*16 >= SEA_LEVEL and names.intersection({"minecraft:stone","minecraft:deepslate"}): above_sea_rock+=1
            if "realscale:sky_blossom_isles" in section.get("biomes",{}).get("palette",[]): sky_biome+=1
        if (chunk.get("xPos"),chunk.get("zPos"))==target_chunk:
            found=True
            # Raw saved encoding parity check; palette order changes may cause
            # mismatch even when semantic block identities agree.
            enc={"sections":[{k:sec.get(k) for k in ("Y","block_states","biomes")} for sec in chunk.get("sections",[])],
                 "heightmaps":chunk.get("Heightmaps",{})}
            target_encoding_sha256=hashlib.sha256(json.dumps(enc,sort_keys=True,separators=(",",":")).encode()).hexdigest()
if not found:
    raise RuntimeError("RCON target never became a persisted FULL Anvil chunk: "+repr(target_chunk))
report={
    "schema":"realscale:extended_terrain_server_proof/v1",
    "preset":PRESET,
    "noise_settings":"realscale:extended_terrain",
    "seed":SEED,
    "reference_noise":REFERENCE,
    "sky_cell_fastpath":SKY_CELL,
    "sky_cell_classified":any("REALSCALE_EXTENDED_SKY_CELL_CLASSIFIED" in line for line in log),
    "timings":timings,
    "height_sections_per_column":254,
    "nonair_palette_sections":nonair_sections,
    "all_air_palette_sections":all_air_sections,
    "region_bytes":sum(p.stat().st_size for p in regions),
    "target_raw_blocks_biomes_heightmap_sha256":target_encoding_sha256,
    "timing_note":"Startup includes Gradle; target wait includes RCON and neighboring chunk work. Not FPS or isolated noise CPU.",
    "min_persisted_block_section":section_min,
    "max_persisted_block_section":section_max,
    "bottom_bedrock_sections":bottom_bedrock,
    "sea_level":SEA_LEVEL,
    "below_sea_mixed_air_rock_palette_sections":buried_air,
    "mining_ore_palette_sections":mining_ore,
    "above_sea_rock_palette_sections":above_sea_rock,
    "sky_island_biome_sections":sky_biome,
    "target_full_chunk":list(target_chunk),
    "full_saved_chunks":full_count,
    "region_files":len(regions),
    "verified_three_realm_generator_ids":True,
    "proof":"real_Anvil_full_chunk_and_saved_level_dat_not_visual_cave_tour",
}
output=ROOT/"build/extended-terrain-anvil-report.json"
output.write_text(json.dumps(report,indent=2,sort_keys=True)+"\n")
print("REALSCALE_EXTENDED_TERRAIN_ANVIL_REPORT",json.dumps(report,sort_keys=True),flush=True)
if SKY_CELL:
    assert report["sky_cell_classified"],"Opt-in native sky cell proof did not execute"
assert section_min==-127 and bottom_bedrock>0,"No real bedrock at Y=-2032"
assert section_max<=126,"Block section exceeds supported upper bound"
assert mining_ore>0,"No actual sea-relative mineral palette recorded"
# A single ocean/lowland sample cannot establish mountain relief or dry cave topology.
assert sky_biome==0,"Sky island biome leaked into Extended Terrain"
print("REALSCALE_EXTENDED_TERRAIN_ANVIL_PASS",flush=True)
