# GeoMorph 72 development snapshot

Code-only development batch. The 72-entry v4 research catalog remains the source of names; the new Java enum supplies **authored prototype** amplitude/wavelength and shape branches. No real-data calibration was performed for these coefficients. No new public world type is enabled in the mod.

- Meter-native surface codec uses the canonical gradient conversion, a bounded synthetic base, three shared triangle anchors, deterministic regional environmental proxies, a four-way set-associative 256-slot lock-free anchor cache and process-aware transition weights. Per-column memoization avoids recomputing Y-invariant fields. Ocean columns return before initializing the regional engine or sampling terrain kernels; coastal anchors skip unused climate/proxy inputs. Process-compatibility weights reduce implausible mountain/desert/wetland mixing while retaining shared-edge support; seam derivatives still need numerical validation.
- Priority-flood local drainage solves depressions and runoff, but boundary cells are provisional outlets; no cross-tile hydrology or carving is wired yet.
- Offline measurement requires documented mean-sea-level normalization and datum offset, records native resolution and spatial bounds, absolute curvature, multi-scale roughness and directional semivariograms. Aggregation rejects overlapping samples where bounds permit, preserves joint train/holdout vectors, and never labels evidence as a runtime fit. Runtime prototype is not calibrated by this evidence yet.
- Optional exporter creates a separate experimental datapack and never edits installed world resources. Use a fresh world later; the existing preset, saves, caves, rendering and public defaults are untouched.
- Fluvial, glacial, karst, arid, coastal and wetland profiles use a multi-scale contour-channel proxy instead of parallel sinusoidal grooves. Unused channel/cellular kernels are gated by profile variant, and integer powers use multiplication chains to reduce hot-path math cost. Volcanic, karst, arid and periglacial landforms use jittered cellular centers rather than obvious repeated cone grids. This is still visual morphology, not a routed watershed; the drainage solver remains the source for later hydrology integration. Detailed lithology and fine-scale DEM calibration remain unfinished.
- Performance limits and 1:1 coordinate contract are design targets; actual generated terrain and performance must be checked separately. The current noise lattice is 4m noise cells (size=1 means 4 * 1); the linear final density need not be interpolated. Runtime micro-relief remains floored at 24m (six cells per wavelength) to prevent aliasing. The conservative prototype height envelope includes the 1.2 amplitude jitter: -55m to 1807m. Unit test source is included, not executed as part of this code-only task.

Deferred validation: compile, registry boot, multi-seed saved world, metric height/slope comparisons, boundary checks, same-machine p95 generation/memory benchmarks, hydrology reconciliation, actual 1m DEM acquisition and calibration.

## Terrain signature measurement update

The current offline measurement schema is `realscale:geomorph_sample/v2` and records `metric_version=multiscale_tpi_curvature_relief_tri_v1`. The evidence aggregator emits `realscale:geomorph_evidence/v3`.

Metric radii are expressed in meters and converted to the projected DEM grid. Unsupported scales are omitted rather than upsampled. The pipeline keeps native source resolution and source hashes in every sample, and it refuses to combine DTM and DSM evidence or different metric versions in one profile.

Before a sample can be considered for sea-relative terrain fitting, its vertical datum must be normalized to mean sea level with a documented conversion. An integer offset without provenance is not sufficient.
