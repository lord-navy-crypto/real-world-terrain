#!/usr/bin/env python3
"""Emit an isolated experimental datapack from the existing v2 graph.
Never modify repository resources, an existing world or public preset tags.
Usage: python3 research/geomorph/export_experimental.py --out NEW_DIRECTORY
"""
import argparse
import json
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]
SOURCE=ROOT/"neoforge/src/main/resources/data/realscale/worldgen"
OLD="realscale:natural_automate/"
NEW="realscale:geomorph_metric_v1/"

def read(p):
    return json.loads((SOURCE/p).read_text(encoding="utf-8"))

def replace(obj):
    if isinstance(obj,str):return obj.replace(OLD,NEW)
    if isinstance(obj,list):return [replace(x) for x in obj]
    if isinstance(obj,dict):return {k:replace(v) for k,v in obj.items()}
    return obj

def export(out):
    out=Path(out)
    if out.exists():raise ValueError("output directory must not exist")
    def write(path,value):
        p=out/path;p.parent.mkdir(parents=True,exist_ok=True)
        p.write_text(json.dumps(value,indent=2)+"\n",encoding="utf-8")
    write("pack.mcmeta",{"pack":{"pack_format":48,"description":"GeoMorph metric prototype - experimental new worlds only"}})
    prefix=Path("data/realscale/worldgen")
    original=read("density_function/natural_automate/height_signal.json")
    source=original["input"]["argument"]
    env=source["environment"]
    metric={"type":"realscale:geomorph_metric","continent":source["continents"],
            "erosion":source["selector"],"temperature":env["temperature"],
            "humidity":env["humidity"],"regional_selector":env["region_selector"]}
    write(prefix/"density_function/geomorph_metric_v1/height_signal.json",metric)
    for name in ("terrain_density","preliminary_density"):
        write(prefix/f"density_function/geomorph_metric_v1/{name}.json",replace(read(f"density_function/natural_automate/{name}.json")))
    write(prefix/"noise_settings/geomorph_metric_v1.json",replace(read("noise_settings/natural_automate_v2.json")))
    preset=read("world_preset/natural_automate_three_realms.json")
    preset["dimensions"]["minecraft:overworld"]["generator"]["settings"]="realscale:geomorph_metric_v1"
    write(prefix/"world_preset/geomorph_metric_experimental.json",preset)
    # Explicit opt-in pack selection. No default main-mod resource changes.
    write("data/minecraft/tags/worldgen/world_preset/normal.json",{"replace":False,"values":["realscale:geomorph_metric_experimental"]})

if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("--out",required=True,type=Path)
    export(p.parse_args().out)
