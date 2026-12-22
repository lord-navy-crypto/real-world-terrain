# Test 32 — regional natural lake footprints and local spill outlets (V4)
Base 6f68e649e60adedccad49762b61be8f9be5f7914. V1–V3 resource IDs and
algorithms retained. New V4 world settings only for the two GeoMorph presets.

The overlay uses raw terrain already cached in the V3 drainage plan. Strict
local minima are candidate seeds. A deterministic minimax search over a
13x13 raster identifies the lowest escape to the perimeter. The connected
sublevel component must be inland, bounded strictly inside that window,
at least two cells, uniquely lowest at the seed (no lower cell), and 3–64
mapped blocks deep. The escape perimeter must have terrain below the spill
stage. No candidate is invented in unsupported broad flats or deeper basins.
Overlapping footprints/outlets are rejected against higher-priority
candidates (highest stage, global coordinate tie); the fixed scan halo covers
every competitor even if it is itself rejected.

Lake surface stage is constant over the connected footprint. Bilinear
footprint support and actual raw column elevation constrain the shoreline;
the raw bed is preserved, and the same sample determines the aquifer band.
A short, narrow spill corridor runs from the lake to the first descending
point after the saddle, with a monotone stage, smooth edge falloff and
64-block maximum local incision. Existing V3 rivers remain unchanged
outside this overlay. Ocean columns are never modified.

This is a **static bounded lake model**, not a complete Fill–Spill–Merge
depression hierarchy or a mass-conserving dynamic hydrology simulation.
V3 upstream runoff is not re-routed through the lake graph, lake stage
assumes filled-to-spill, and sub-raster ridges/shorelines can differ from
the coarse footprint. No seasonal filling/evaporation, sediment transport,
or global closed-basin outlet is claimed. Methods inspired by depression
hierarchy / Fill–Spill–Merge hydrology; see Barnes/Callaghan and
https://gmd.copernicus.org/articles/18/1463/2025/.

Performance: overlay reuses the immutable V3 raw grid without additional
height source calls during plan construction; strict-minimum search cuts
candidate count; eight-plan LRU plus recent-plan thread-local. It adds CPU
and memory for candidate footprints, so profile actual generation before
certifying stable. Existing V3 river cache/horizon unchanged.

Tests: synthetic nine-cell lake, uniform stage, natural bed, sills/outlet,
signed seams, eviction, ocean/deep/flat rejection, dual sea-relative band.
Actual server audit attempts two separated lake centers at equal stage
when a candidate is found in six searched origins; no candidate is logged
as such, not counted as a lake verification.

Audit refinement after the first CI: a valid coarse footprint can contain
shallow edge columns. Choose lake probes with at least five blocks of raw
water depth, at least 32 blocks apart, on equal modeled stage, searching
multiple candidate interiors. Still require two actual persisted water
blocks when a pair is identified; shallow shoreline is not counted as
verified water. This changes diagnostics only, not V4 terrain generation.
