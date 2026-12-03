#!/usr/bin/env python3
"""Offline GeoMorph catalog contracts; not the production Minecraft generator."""
from __future__ import annotations
import argparse
import hashlib
import json
import math
from pathlib import Path

CATALOG = Path(__file__).with_name("catalog.json")

def load_catalog(path=CATALOG):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    if data["schema"] != "realscale:geomorph_catalog/v4":
        raise ValueError("unknown schema")
    scale = data["scale"]
    if scale["meters_per_block"] != dict(x=1,y=1,z=1) or scale["vertical_compression"] or scale["overflow_policy"] != "reject":
        raise ValueError("strict 1:1 metric contract required")
    if not scale["min_y"] <= scale["sea_y"] <= scale["max_y"] <= 2031:
        raise ValueError("invalid dimension budget")
    cfg = data["planning"]
    if not 1 <= cfg["max_active_kernels"] <= 3 or cfg["region_size_m"] <= 0 or not 1 <= cfg["cache_max_anchor_entries_per_world"] <= 256:
        raise ValueError("unbounded planning budget")
    profiles = data["profiles"]
    if len(profiles) < 60 or len({p["id"] for p in profiles}) != len(profiles):
        raise ValueError("need at least 60 unique types")
    for p in profiles:
        if not all(p.get(k) for k in ("id","group","process","substrate","reference_candidates")):
            raise ValueError("incomplete profile")
        params=p.get("prototype_parameters",{})
        if not all(k in params for k in ("group_index","kernel_variant","amplitude_m","wavelength_m","micro_amplitude_m","micro_wavelength_m","provenance")):
            raise ValueError("missing generated Java profile parameters")
        if not (0 <= params["group_index"] < 12 and 0 <= params["kernel_variant"] < 6
                and 0 < params["amplitude_m"] <= 540 and 0 < params["wavelength_m"] <= 3000
                and 0 < params["micro_amplitude_m"] <= 8 and 4 <= params["micro_wavelength_m"] <= 32
                and params["provenance"] == "authored_placeholder_not_dem_fit"):
            raise ValueError("invalid authored prototype parameters")
        if p["status"] != "candidate_unfitted":
            raise ValueError("catalog is research-only; verified fits require a separate evidence manifest")
    return data

def metric_bounds(low_m, high_m, *, datum_offset_m=0, min_y=-64, max_y=2031):
    """One meter per block on Y, with conservative bounds; never clamp or rescale.
    Offset is explicit and integral; a sea-relative source should use sea_y as offset.
    """
    if not all(math.isfinite(v) for v in (low_m, high_m, datum_offset_m)):
        raise ValueError("non-finite elevations")
    if low_m > high_m or int(datum_offset_m) != datum_offset_m or min_y > max_y:
        raise ValueError("invalid elevation interval or datum offset")
    low, high = math.floor(low_m + datum_offset_m), math.ceil(high_m + datum_offset_m)
    if low < min_y or high > max_y:
        raise ValueError("metric terrain exceeds dimension budget")
    return low, high

def region_key(x, z, size=4096):
    if size <= 0:
        raise ValueError("invalid region size")
    return x // size, z // size

def plan_candidates(seed, x, z, eligible_ids, max_active=3):
    """Stable regional shortlist prototype. Caller supplies geologically eligible IDs.
    Candidate selection is regional, not per voxel; this is not a transition solver.
    Only verified runtime profiles should be passed by a future production caller.
    """
    if not 1 <= max_active <= 3:
        raise ValueError("active-kernel budget exceeded")
    rx, rz = region_key(x, z)
    ids = set(eligible_ids)
    def rank(profile):
        key = json.dumps([seed,rx,rz,profile], separators=(",",":")).encode()
        return hashlib.sha256(key).digest(), profile
    return tuple(sorted(ids, key=rank)[:max_active])

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", type=Path, default=CATALOG)
    args = parser.parse_args()
    data = load_catalog(args.catalog)
    print(json.dumps({"types":len(data["profiles"]), "groups":len({p["group"] for p in data["profiles"]}), "runtime_verified":0, "scale":data["scale"]}, ensure_ascii=False))
