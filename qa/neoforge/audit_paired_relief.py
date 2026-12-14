#!/usr/bin/env python3
"""Measure paired saved-world solid heightmaps, not the nominal build ceiling.

Use same seed, matched generated regions, and report sampling coverage. This is
a geographic comparison, not proof that sampled terrain is representative.
"""
import argparse
import json
import math
import pathlib
import statistics

def unpack_heightmap(words, min_y, height, sea):
    bits=height.bit_length()
    per=64//bits
    mask=(1<<bits)-1
    if len(words)!=(256+per-1)//per:
        raise ValueError("incorrect packed heightmap word count")
    output=[]
    for i in range(256):
        v=(int(words[i//per]) >> ((i%per)*bits)) & mask
        if not 0<=v<=height:
            raise ValueError("heightmap entry exceeds dimension")
        output.append(None if v==0 else min_y+v-1-sea)
    return output

def read_world(path, min_y, height, sea):
    from realscale_headless_qa import iter_region_chunks
    result={}
    for region in sorted((path/"region").glob("r.*.*.mca")):
        for c in iter_region_chunks(region):
            if c.get("Status")!="minecraft:full": continue
            data=c.get("Heightmaps",{}).get("OCEAN_FLOOR")
            if data is None: continue
            result[(c["xPos"],c["zPos"])]=unpack_heightmap(data,min_y,height,sea)
    return result

def summarize(values):
    land=sorted(v for v in values if v>=0)
    def quantile(q):return land[round((len(land)-1)*q)] if land else None
    return {"columns":len(values),"land_columns":len(land),
            "land_fraction":len(land)/len(values) if values else None,
            "land_mean":statistics.fmean(land) if land else None,
            "land_median":quantile(.5),"land_p90":quantile(.9),"land_p99":quantile(.99),
            "land_max":land[-1] if land else None,
            "land_under_438_fraction":sum(v<438 for v in land)/len(land) if land else None,
            "land_over_1752_fraction":sum(v>1752 for v in land)/len(land) if land else None}

def compare(a,b):
    keys=sorted(a.keys() & b.keys())
    pairs=[(x,y) for k in keys for x,y in zip(a[k],b[k]) if x is not None and y is not None]
    if not pairs: raise ValueError("no matched FULL columns")
    low=[abs(y-x) for x,y in pairs if 0<=x<=256]
    high=[y-x for x,y in pairs if x>256]
    return {"matched_chunks":len(keys),"natural_chunks":len(a),"extended_chunks":len(b),
            "natural":summarize([x for x,y in pairs]),"extended":summarize([y for x,y in pairs]),
            "lowland_abs_delta_mean":statistics.fmean(low) if low else None,
            "highland_delta_mean":statistics.fmean(high) if high else None,
            "reference_earth_scaled_mean":797*3872/8848,
            "note":"Matched columns only; seed equality and sampling representativeness must be established externally."}

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("natural",type=pathlib.Path);p.add_argument("extended",type=pathlib.Path)
    args=p.parse_args()
    print(json.dumps(compare(read_world(args.natural,-64,2096,63),read_world(args.extended,-2032,4064,-1905)),indent=2))
if __name__=="__main__":main()
