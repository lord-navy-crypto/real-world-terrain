# Structural geology reference fields

This branch adds offline metric geometry for folded strata, finite fault offsets, stratigraphic unit assignment and a first-pass aquifer/permeability mask.

## Implemented

- Oriented fold trains with cross-strike wavelength, axial warp and bounded asymmetry.
- Finite fault traces with throw across a damage zone and smooth tip taper.
- Structural horizons composed from regional dip, fold geometry and fault displacement.
- Depth-to-unit mapping using explicit layer thicknesses and deterministic boundaries.
- Saturated/permeable lithology masks using per-unit hydraulic conductivity and a supplied water table.

## Run

~~~bash
python3 -m unittest discover -s research/geomorph -p 'test_structural_geology.py' -v
~~~

## Scope and limitations

These are geometric reference fields. They do not simulate stress tensors, fault mechanics, compaction, diagenesis, karst dissolution, groundwater flow or mineral precipitation. The aquifer mask is not a Darcy solver. Layer indices are not Minecraft block IDs and no surface-rule or block-placement code is changed.

Promotion requires matching structural measurements from independent geological sections/DEM samples, continuity at region boundaries, material-mapping contracts and actual saved-world tests. Keep this separate from biome selection.
