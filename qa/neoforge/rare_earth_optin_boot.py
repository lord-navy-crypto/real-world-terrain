#!/usr/bin/env python3
"""Opt-in Rare Earth real NeoForge boot and persisted vanilla-spawn proof."""
import gzip
import os
import pathlib
import signal
import subprocess
import threading
import time

from rcon_worldgen_smoke import Rcon
from realscale_headless_qa import read_nbt

ROOT=pathlib.Path(__file__).resolve().parents[2]/"neoforge"
PROFILE=os.environ.get("REALSCALE_RARE_PROFILE","rare-earth")
if PROFILE != "rare-earth":
    raise SystemExit("Only the independent rare-earth profile is supported")
world_name="rare-earth-lab"
PRESET="realscale:tva_rare_earth_ecosystems_three_realms"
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
try:
    deadline=time.monotonic()+490
    while time.monotonic()<deadline and not ready.is_set() and p.poll() is None:
        time.sleep(1)
    if not ready.is_set():
        raise RuntimeError("Experimental Rare Earth server boot failed")
    rcon=Rcon(timeout=90)
    try:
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
regions=list(worlds[0].parent.glob("region/*.mca"))
if not regions or not any(path.stat().st_size>=8192 for path in regions):
    raise AssertionError("Experimental world has no persisted real Anvil chunks")
print("PASS: opt-in world, vanilla spawn and source codecs verified",
      PROFILE,worlds[0],len(regions),flush=True)
