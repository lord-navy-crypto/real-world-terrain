#!/usr/bin/env python3
"""Semantic persisted-Anvil block/biome/heightmap equality for a real A/B.

Minecraft blockstate palettes can use different storage orders despite identical
blocks. Decode each state index instead of comparing raw NBT lists. Also compare
a vanilla-vs-vanilla control world to detect scheduler nondeterminism.
"""
import pathlib
import sys
import zlib
import gzip

sys.path.insert(0,str(pathlib.Path(__file__).resolve().parent))
from realscale_headless_qa import read_nbt

WAYPOINTS=((1024,1024),(-2048,1536),(4096,-2048))
MASK=(1<<64)-1

def region_path(project,rx,rz):
    root=pathlib.Path(project)
    hits=list(root.glob(f"run/**/region/r.{rx}.{rz}.mca"))
    hits=list(dict.fromkeys(hits))
    if len(hits)!=1:
        raise AssertionError(f"Expected one saved region {rx},{rz}: {hits}")
    return hits[0]

def load_chunk(root,x,z):
    cx,cz=x//16,z//16
    data=region_path(root,cx//32,cz//32).read_bytes()
    slot=cx%32 + (cz%32)*32
    off=int.from_bytes(data[slot*4:slot*4+3],"big")*4096
    if off==0:raise AssertionError(f"Missing chunk {cx},{cz}")
    size=int.from_bytes(data[off:off+4],"big")
    typ=data[off+4]
    body=data[off+5:off+4+size]
    raw=zlib.decompress(body) if typ==2 else gzip.decompress(body) if typ==1 else body
    return read_nbt(raw)

def ids_from_palette(container,blocks):
    palette=container.get("palette",[])
    if not palette:return ()
    if blocks:
        normalized=[(p["Name"],tuple(sorted(p.get("Properties",{}).items())))
                    for p in palette]
        size=4096;bits=max(4,(len(palette)-1).bit_length())
    else:
        normalized=[str(p) for p in palette]
        size=64;bits=max(1,(len(palette)-1).bit_length())
    if len(palette)==1:return (normalized[0],)*size
    data=container.get("data",[])
    per_long=64//bits;mask=(1<<bits)-1
    ret=[]
    for i in range(size):
        word=i//per_long
        if word>=len(data):
            raise AssertionError("Truncated NBT block/biome palette index data")
        index=((data[word]&MASK)>>((i%per_long)*bits))&mask
        if index>=len(normalized):raise AssertionError("Invalid blockstate palette index")
        ret.append(normalized[index])
    return tuple(ret)

def sections(nbt,blocks):
    values={}
    for sec in nbt.get("sections",[]):
        y=sec["Y"]
        container=sec.get("block_states" if blocks else "biomes",{})
        if container.get("palette"):
            values[y]=ids_from_palette(container,blocks)
    return values

def summarize_mismatch(a,b,chunk_x,chunk_z):
    mismatches=[]
    for kind in ("blocks","biomes"):
        lhs=sections(a,kind=="blocks");rhs=sections(b,kind=="blocks")
        count=0;example=None
        for sy in sorted(set(lhs)|set(rhs)):
            missing="minecraft:air" if kind=="blocks" else None
            left=lhs.get(sy,((missing,()) if kind=="blocks" else missing,)*(4096 if kind=="blocks" else 64))
            right=rhs.get(sy,((missing,()) if kind=="blocks" else missing,)*(4096 if kind=="blocks" else 64))
            for i,(x,y) in enumerate(zip(left,right)):
                if x!=y:
                    count+=1
                    if example is None:
                        if kind=="blocks":
                            local_y=i//256
                            local_z=(i%256)//16
                            local_x=i%16
                            example={
                                "section_y":sy,
                                "palette_index":i,
                                "world_pos":[chunk_x*16+local_x,sy*16+local_y,chunk_z*16+local_z],
                                "before":str(x)[:120],
                                "after":str(y)[:120],
                            }
                        else:
                            example={"section_y":sy,"palette_index":i,
                                     "before":str(x)[:120],"after":str(y)[:120]}
        if count:mismatches.append((kind,count,example))
    for kind in ("Heightmaps","structures"):
        left=a.get(kind,{})
        right=b.get(kind,{})
        if left!=right:
            if kind=="Heightmaps":
                detail=[key for key in sorted(set(left)|set(right))
                        if left.get(key)!=right.get(key)]
            else:
                detail=[key for key in sorted(set(left)|set(right))
                        if left.get(key)!=right.get(key)]
            mismatches.append((kind,detail[:20],None))
    return mismatches

def worldgen_signature(root):
    level=pathlib.Path(root)/"run"/"geomorph-preview-smoke"/"level.dat"
    if not level.is_file():
        raise AssertionError(f"Missing persisted level.dat for worldgen identity: {level}")
    nbt=read_nbt(gzip.decompress(level.read_bytes()))
    data=nbt.get("Data",nbt)
    worldgen=data.get("WorldGenSettings",{})
    dimensions=worldgen.get("dimensions",{})
    enabled=tuple(sorted(data.get("DataPacks",{}).get("Enabled",[])))
    disabled=tuple(sorted(data.get("DataPacks",{}).get("Disabled",[])))
    return {
        "seed":worldgen.get("seed"),
        "generate_features":worldgen.get("generate_features"),
        "bonus_chest":worldgen.get("bonus_chest"),
        "dimensions":dimensions,
        "enabled_packs":enabled,
        "disabled_packs":disabled,
    }

def assert_same_worldgen_identity(reference,other,label):
    a=worldgen_signature(reference)
    b=worldgen_signature(other)
    print(f"REALSCALE_BEARDIFIER_WORLDGEN_IDENTITY {label}: "
          f"seed={b['seed']} dimensions={sorted(b['dimensions'])} "
          f"enabled_packs={len(b['enabled_packs'])}",flush=True)
    if a!=b:
        raise AssertionError(f"{label} level.dat worldgen identity differs: "
                             f"reference_seed={a['seed']} other_seed={b['seed']} "
                             f"reference_dimensions={sorted(a['dimensions'])} "
                             f"other_dimensions={sorted(b['dimensions'])} "
                             f"reference_packs={a['enabled_packs']} "
                             f"other_packs={b['enabled_packs']}")

def compare_pair(before,after,label,pass_marker):
    failed=False
    for x,z in WAYPOINTS:
        a=load_chunk(before,x,z)
        b=load_chunk(after,x,z)
        mismatch=summarize_mismatch(a,b,x//16,z//16)
        if mismatch:
            print(f"REALSCALE_BEARDIFIER_ANVIL_MISMATCH {label} {x},{z}: {mismatch}",flush=True)
            failed=True
        else:
            print(f"{pass_marker}: {x} {z}",flush=True)
    if failed:
        raise AssertionError(label+" saved blocks/biomes/heightmaps/structure data differ")

def compare(baseline,control,optimized):
    # The world seed alone is insufficient: assert the exact saved worldgen
    # settings and enabled datapacks match before comparing generated chunks.
    assert_same_worldgen_identity(baseline,control,"FULL_HEIGHT_CONTROL")
    assert_same_worldgen_identity(baseline,optimized,"VERTICAL_TRIM")
    # First establish that two independent full-height runs are deterministic.
    # If this fails, an optimized-vs-baseline mismatch cannot be attributed
    # to the optimization because the baseline itself is not repeatable.
    compare_pair(baseline,control,"FULL_HEIGHT_CONTROL",
                 "REALSCALE_BEARDIFIER_ANVIL_CONTROL_PARITY_PASS")
    compare_pair(baseline,optimized,"VERTICAL_TRIM",
                 "REALSCALE_BEARDIFIER_ANVIL_BLOCK_PARITY_PASS")

if __name__=="__main__":
    if len(sys.argv)!=4:raise SystemExit("usage: compare_beardifier_saved_regions.py baseline control optimized")
    compare(sys.argv[1],sys.argv[2],sys.argv[3])
