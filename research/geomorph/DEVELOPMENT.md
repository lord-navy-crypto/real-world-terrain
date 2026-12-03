# GeoMorph 72 development snapshot

Code-only development batch. The 72-entry research catalog remains the source of names; the new Java enum supplies **authored prototype** amplitude/wavelength and shape branches. No real-data calibration was performed for these coefficients. No new public world type is enabled in the mod.

- Meter-native surface codec uses the canonical gradient conversion, a bounded synthetic base, three shared triangle anchors, deterministic regional environmental proxies and a bounded 256-entry cache. Per-column memoization avoids recomputing Y-invariant fields. Triangle edge continuity is C0; terrain slope/biome transitions need validation.
- Priority-flood local drainage solves depressions and runoff, but boundary cells are provisional outlets; no cross-tile hydrology or carving is wired yet.
- Offline measurement records native resolution, projected/geographic bounds, absolute curvature, multi-scale roughness and directional semivariograms. Aggregation rejects overlapping samples where bounds permit, preserves joint train/holdout vectors, and never labels evidence as a runtime fit. Runtime prototype is not calibrated by this evidence yet.
- Optional exporter creates a separate experimental datapack and never edits installed world resources. Use a fresh world later; the existing preset, saves, caves, rendering and public defaults are untouched.
- Prototype shape kernels are not a full geological simulator; coast/river coupling, detailed geology and fine-scale fit remain unfinished.
- Performance limits and 1:1 coordinate contract are design targets; actual generated terrain and performance must be checked separately. Unit test source is included, not executed as part of this code-only task.

Deferred validation: compile, registry boot, multi-seed saved world, metric height/slope comparisons, boundary checks, same-machine p95 generation/memory benchmarks, hydrology reconciliation, actual 1m DEM acquisition and calibration.
