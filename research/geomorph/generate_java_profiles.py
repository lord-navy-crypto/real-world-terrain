#!/usr/bin/env python3
"""Generate the Java profile enum from the GeoMorph research catalog."""
from __future__ import annotations
import argparse
import json
import math
import re
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]
DEFAULT_CATALOG=ROOT/"research/geomorph/catalog.json"
DEFAULT_OUTPUT=ROOT/"neoforge/src/main/java/org/realscale/neoforge/GeoMorphProfile.java"

def validate_dimension_contract(data):
    """Reject scale/dimension drift before any Java source is compiled."""
    scale=data["scale"]
    dimension=json.loads((ROOT/"neoforge/src/main/resources/data/realscale/dimension_type/georeal_ultimate_overworld.json").read_text(encoding="utf-8"))
    noise=json.loads((ROOT/"neoforge/src/main/resources/data/realscale/worldgen/noise_settings/georeal_ultimate.json").read_text(encoding="utf-8"))
    preset=json.loads((ROOT/"neoforge/src/main/resources/data/realscale/worldgen/world_preset/georeal_ultimate.json").read_text(encoding="utf-8"))
    expected_height=scale["max_y"]-scale["min_y"]+1
    if dimension["min_y"]!=scale["min_y"] or dimension["height"]!=expected_height:
        raise ValueError("GeoMorph Y bounds do not match the selected dimension type")
    if dimension["logical_height"]!=expected_height:
        raise ValueError("GeoMorph logical height does not match its physical dimension")
    if noise["noise"]["min_y"]!=scale["min_y"] or noise["noise"]["height"]!=expected_height:
        raise ValueError("GeoMorph Y bounds do not match the selected noise settings")
    if noise["sea_level"]!=scale["sea_y"]:
        raise ValueError("GeoMorph sea-level datum does not match noise settings")
    # Minecraft cell spacing is 4 * size; size=1 therefore uses 4-block cells
    # horizontally and vertically, then interpolates. This preserves 1:1 scale,
    # but does not claim one-meter procedural sampling resolution.
    if noise["noise"]["size_horizontal"]<=0 or noise["noise"]["size_vertical"]<=0:
        raise ValueError("nonpositive Minecraft density cell size")
    horizontal_spacing=4 * noise["noise"]["size_horizontal"]
    vertical_spacing=4 * noise["noise"]["size_vertical"]
    if horizontal_spacing!=vertical_spacing:
        raise ValueError("anisotropic density sampling is not allowed by the current metric contract")
    metric_source=(ROOT/"neoforge/src/main/java/org/realscale/neoforge/GeoMorphMetric.java").read_text(encoding="utf-8")
    def java_constant(name):
        match=re.search(r"\b"+re.escape(name)+r"\s*=\s*(-?\d+)",metric_source)
        if match is None:
            raise ValueError("missing Java metric constant: "+name)
        return int(match.group(1))
    for name,key in (("MIN_Y","min_y"),("MAX_Y","max_y"),("SEA_Y","sea_y")):
        if java_constant(name)!=scale[key]:
            raise ValueError("Java "+name+" does not match the GeoMorph catalog scale")
    if java_constant("DENSITY_SAMPLE_SPACING_BLOCKS")!=horizontal_spacing:
        raise ValueError("Java density sample spacing does not match Minecraft noise settings")
    if java_constant("MIN_RESOLVABLE_WAVELENGTH_SAMPLES")*horizontal_spacing<24:
        raise ValueError("preserve the 24m micro-relief wavelength floor for existing preview worlds")
    if dimension["coordinate_scale"]!=1.0:
        raise ValueError("dimension coordinate_scale must preserve horizontal 1:1 meters")
    if noise["noise"]["height"]%16!=0:
        raise ValueError("Minecraft noise height must be aligned to 16-block sections")
    terrain_density=json.loads((ROOT/"neoforge/src/main/resources/data/realscale/worldgen/density_function/georeal_ultimate/terrain_density.json").read_text(encoding="utf-8"))
    gradient=terrain_density["argument2"]
    expected_from=(scale["sea_y"]-scale["min_y"])/128.0
    expected_to=(scale["sea_y"]-(scale["max_y"]+1))/128.0
    if gradient.get("type")!="minecraft:y_clamped_gradient":
        raise ValueError("terrain density must retain the canonical Y gradient")
    if gradient.get("from_y")!=scale["min_y"] or gradient.get("to_y")!=scale["max_y"]+1:
        raise ValueError("terrain gradient must use inclusive minY and exclusive maxY+1")
    from_value=gradient.get("from_value")
    to_value=gradient.get("to_value")
    if not isinstance(from_value,(int,float)) or not math.isfinite(from_value) or abs(from_value-expected_from)>1e-12:
        raise ValueError("terrain gradient lower datum does not preserve the sea-level reference")
    if not isinstance(to_value,(int,float)) or not math.isfinite(to_value) or abs(to_value-expected_to)>1e-12:
        raise ValueError("terrain gradient upper datum does not preserve the sea-level reference")
    overworld=preset["dimensions"]["minecraft:overworld"]
    if (overworld["type"]!="realscale:georeal_ultimate_overworld"
            or overworld["generator"]["settings"]!="realscale:georeal_ultimate"):
        raise ValueError("GeoMorph dimension contract must target the GeoReal Ultimate preset")

    # The experimental kernel is isolated behind its own Extended World Type.
    # The production GeoReal Ultimate and Natural Automate presets remain unchanged.
    preview_id="realscale:georeal_ultimate_geomorph_preview"
    preview_dir=ROOT/"neoforge/src/main/resources/data/realscale/worldgen"
    preview_noise=json.loads((preview_dir/"noise_settings/georeal_ultimate_geomorph_preview.json").read_text(encoding="utf-8"))
    preview_preset=json.loads((preview_dir/"world_preset/georeal_ultimate_geomorph_preview.json").read_text(encoding="utf-8"))
    preview_router=preview_noise["noise_router"]
    preview_overworld=preview_preset["dimensions"]["minecraft:overworld"]
    preview_signal=json.loads((preview_dir/"density_function/georeal_ultimate_geomorph_preview/height_signal.json").read_text(encoding="utf-8"))
    preview_terrain=json.loads((preview_dir/"density_function/georeal_ultimate_geomorph_preview/terrain_density.json").read_text(encoding="utf-8"))
    preview_preliminary=json.loads((preview_dir/"density_function/georeal_ultimate_geomorph_preview/preliminary_density.json").read_text(encoding="utf-8"))
    preview_gradient=preview_terrain["argument2"]
    preview_ref="realscale:georeal_ultimate_geomorph_preview/terrain_density"
    if preview_noise["noise"]!=noise["noise"] or preview_noise["sea_level"]!=scale["sea_y"]:
        raise ValueError("GeoMorph preview must preserve the same 1:1 vertical build contract")
    for key in ("continents","erosion","ridges","temperature","vegetation"):
        if preview_router.get(key)!=noise["noise_router"].get(key):
            raise ValueError("GeoMorph preview must preserve the baseline source for "+key)
    if (preview_router.get("depth")!=preview_ref
            or preview_router.get("final_density")!=preview_ref
            or preview_router.get("initial_density_without_jaggedness")!="realscale:georeal_ultimate_geomorph_preview/preliminary_density"):
        raise ValueError("GeoMorph preview noise router is not connected to the experimental metric kernel")
    if preview_signal.get("type")!="realscale:geomorph_metric":
        raise ValueError("GeoMorph preview height signal must invoke the registered metric codec")
    expected_inputs={
        "continent":"realscale:georeal_ultimate/continents",
        "erosion":"realscale:georeal_ultimate/erosion",
        "temperature":"realscale:georeal_ultimate_geomorph_preview/temperature",
        "humidity":"realscale:georeal_ultimate_geomorph_preview/humidity",
        "regional_selector":"realscale:georeal_ultimate/ridges"
    }
    if any(preview_signal.get(key)!=value for key,value in expected_inputs.items()):
        raise ValueError("GeoMorph preview climate/landform input wiring drifted")
    if (preview_terrain.get("type")!="minecraft:add"
            or preview_terrain.get("argument1")!="realscale:georeal_ultimate_geomorph_preview/height_signal"
            or preview_preliminary.get("type")!="realscale:geomorph_preliminary"
            or preview_preliminary.get("height_signal")!="realscale:georeal_ultimate_geomorph_preview/height_signal"
            or preview_gradient.get("type")!="minecraft:y_clamped_gradient"
            or preview_gradient.get("from_y")!=scale["min_y"]
            or preview_gradient.get("to_y")!=scale["max_y"]+1
            or preview_gradient.get("from_value")!=expected_from
            or preview_gradient.get("to_value")!=expected_to):
        raise ValueError("GeoMorph preview density gradient does not preserve the 1:1 sea-level datum")
    for field,file_name in (("temperature","temperature.json"),("humidity","humidity.json")):
        climate=json.loads((preview_dir/"density_function/georeal_ultimate_geomorph_preview"/file_name).read_text(encoding="utf-8"))
        if climate!=noise["noise_router"]["temperature" if field=="temperature" else "vegetation"]:
            raise ValueError("GeoMorph preview climate field must match the Y-invariant vanilla router source")
        if climate.get("type")!="minecraft:shifted_noise" or climate.get("shift_y")!=0.0 or climate.get("y_scale")!=0.0:
            raise ValueError("GeoMorph preview climate inputs must be Y invariant")
    if (preview_overworld["type"]!=overworld["type"]
            or preview_overworld["generator"]["settings"]!=preview_id):
        raise ValueError("GeoMorph preview world preset must use the existing dimension type and its isolated noise settings")
    for tag_name in ("normal","extended"):
        menu=json.loads((ROOT/"neoforge/src/main/resources/data/minecraft/tags/worldgen/world_preset"/(tag_name+".json")).read_text(encoding="utf-8"))
        if preview_id in menu.get("values",[]):
            raise ValueError("GeoMorph preview must remain hidden from the public "+tag_name+" world menu")

def render(data):
    if data.get("schema")!="realscale:geomorph_catalog/v4":
        raise ValueError("expected GeoMorph catalog v4")
    validate_dimension_contract(data)
    profiles=data.get("profiles",[])
    groups=list(dict.fromkeys(p["group"] for p in profiles))
    expected_groups=["mountain","plateau_basin","fluvial_erosion","fluvial_deposition",
        "glacial_erosion","glacial_deposition","volcanic","karst","aeolian","arid","coastal","wetland_cold"]
    if groups!=expected_groups:
        raise ValueError("catalog group order no longer matches transition/kernel indices")
    planning=data["planning"]
    if (planning["region_size_m"]!=4096
            or planning["max_active_kernels"]!=3
            or planning["cache_max_anchor_entries_per_world"]!=256):
        raise ValueError("catalog planning budget does not match the Java runtime constants")
    pairs=set();lines=[]
    for p in profiles:
        params=p["prototype_parameters"]
        gi=params["group_index"];variant=params["kernel_variant"]
        if gi!=groups.index(p["group"]) or not 0<=variant<(9 if gi in (0,2,6,10) else 8):
            raise ValueError("profile group/kernel mapping is inconsistent: "+p["id"])
        key=(gi,variant)
        if key in pairs:raise ValueError("duplicate morphology kernel slot: "+str(key))
        pairs.add(key)
        if params["provenance"]=="dem_pilot_fit_holdout_improved":
            evidence=json.loads((ROOT/p["calibration_evidence"]).read_text())
            fit=next(item for item in evidence["results"] if item["profile"]==p["id"])
            if (not fit.get("accepted_for_pilot") or
                not fit["candidate"]["train_loss"]<fit["baseline"]["train_loss"] or
                not fit["candidate"]["holdout_loss"]<fit["baseline"]["holdout_loss"] or
                params["amplitude_m"]!=fit["candidate"]["amplitude_m"] or
                params["wavelength_m"]!=fit["candidate"]["wavelength_m"]):
                raise ValueError("pilot calibration evidence mismatch "+p["id"])
        elif params["provenance"]!="authored_placeholder_not_dem_fit":
            raise ValueError("unknown model parameter provenance")
        amp=float(params["amplitude_m"]);wave=float(params["wavelength_m"])
        micro_amp=float(params["micro_amplitude_m"]);micro_wave=float(params["micro_wavelength_m"])
        if not (0<amp<=540 and 0<wave<=3000 and 0<micro_amp<=8 and 4<=micro_wave<=32):
            raise ValueError("prototype parameters exceed current 1:1 envelope: "+p["id"])
        lines.append(f"    {p['id'].upper()}({gi},{variant},{amp:g},{wave:g},{micro_amp:g},{micro_wave:g})")
    expected={(g,v) for g in range(12) for v in range(9 if g in (0,2,6,10) else 8)}
    if len(profiles)!=100 or pairs!=expected or any(
            (p["prototype_parameters"]["group_index"],p["prototype_parameters"]["kernel_variant"])!=(i//6,i%6)
            for i,p in enumerate(profiles[:72])):
        raise ValueError("100 profile table must retain legacy 72 ordinal slots and all expanded variants")
    return """package org.realscale.neoforge;

/** Generated from research/geomorph/catalog.json. Do not edit by hand. */
public enum GeoMorphProfile {
"""+",\n".join(lines)+""";
    final int group,variant;
    final double amplitude,wavelength,microAmplitude,microWavelength;
    GeoMorphProfile(int group,int variant,double amplitude,double wavelength,
                    double microAmplitude,double microWavelength){
        this.group=group;this.variant=variant;this.amplitude=amplitude;this.wavelength=wavelength;
        this.microAmplitude=microAmplitude;this.microWavelength=microWavelength;
    }
    public String id(){return name().toLowerCase(java.util.Locale.ROOT);}
}
"""

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--check",action="store_true")
    parser.add_argument("--catalog",type=Path,default=DEFAULT_CATALOG)
    parser.add_argument("--output",type=Path,default=DEFAULT_OUTPUT)
    args=parser.parse_args()
    expected=render(json.loads(args.catalog.read_text(encoding="utf-8")))
    if args.check:
        if not args.output.exists() or args.output.read_text(encoding="utf-8")!=expected:
            raise SystemExit("GeoMorphProfile.java is stale; regenerate it from catalog.json")
        print("GeoMorph profile catalog/source match")
    else:
        args.output.parent.mkdir(parents=True,exist_ok=True)
        args.output.write_text(expected,encoding="utf-8")
        print(f"generated {args.output}")

if __name__=="__main__":
    main()
