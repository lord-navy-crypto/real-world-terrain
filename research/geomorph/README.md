# GeoMorph 72 — metric research and runtime prototype

GeoMorph is an opt-in research branch for a more natural, diverse RealScale terrain generator. Its density codec is registered and referenced only by the separate, hidden `georeal_ultimate_geomorph_preview` experimental world preset. It is deliberately excluded from both normal and extended world menus. Existing production and Natural Automate presets remain unchanged and do not pay its runtime cost. To launch the hidden preview manually, use a new isolated world with `level-type=realscale:georeal_ultimate_geomorph_preview`; never point an existing save at the preview generator. It is not a release of 72 DEM-fitted landforms: all 72 catalog entries are candidate types, and the Java parameters remain explicitly authored placeholders.

## Source of truth

- `catalog.json` v4 is the authoritative list of 72 profile IDs, 12 ordered process groups, kernel variants, macro amplitude/wavelength and micro-relief parameters.
- `generate_java_profiles.py` generates `GeoMorphProfile.java`. The NeoForge `compileJava` task has a pre-compile consistency gate; never edit the generated enum manually.
- Group order is part of the runtime contract because transition compatibility and shape-kernel indices refer to it. The generator rejects an order change until the Java kernel and compatibility matrix are updated together.

## Runtime prototype

- One block represents one meter in X, Y and Z. Macro amplitudes and wavelengths and catalogued micro-relief candidates are expressed in meters. No vertical compression, automatic clipping or rescaling is allowed. The selected Minecraft noise settings use size_horizontal=1 and size_vertical=1. Minecraft's cell size is 4 * size, so the current noise cells are 4 blocks (4m) horizontally and vertically. The preview final density is not explicitly interpolated; it can be evaluated at every block in a cell. Scale remains 1:1. Runtime micro-relief wavelengths are floored at 24m (six 4m cells per wavelength; the existing 24m floor is unchanged) to prevent sub-sampled aliasing; finer detail requires a separate surface-detail pass.
- The current prototype dimension is Y=-64..2031 with sea level Y=63. The conservative procedural envelope includes the maximum 1.2 anchor-amplitude multiplier: the lowest ocean floor is -55m and the highest possible land surface is 1807m, leaving 224m of headroom. Any real DEM whose translated elevations exceed the dimension range is rejected. This vertical span cannot represent the full Earth's deepest ocean basins and highest mountains simultaneously; those samples need a separately engineered dimension strategy, never compression.
- The regional planner uses a 4096m anchor grid and shared triangle vertices. At most three profile kernels contribute at a sample. A process-compatibility matrix reduces implausible cross-fades such as unrelated desert/wetland or volcanic/marsh combinations.
- The four-way atomic anchor cache is shared by generation workers (256 entries by default, 64 under low-memory performance profiles). Orientation, amplitude and wavelength are precomputed per anchor. Ocean columns bypass profile-kernel work; a per-thread horizontal memo avoids repeated Y-invariant calculations. The catalog-to-Java generator checks the GeoReal Ultimate dimension type, noise settings and world preset together so a height-range edit cannot silently desynchronize the 1:1 contract.
- Only variants that actually use drainage or radial fields evaluate those kernels; unused channel-noise and cellular-neighbor searches are skipped. Value-noise interpolation uses a quintic fade to flatten first and second derivatives at lattice boundaries. Integer-power expressions in the shape kernels use multiplication chains rather than generic Math.pow calls. A multiscale contour-channel proxy replaces parallel sine grooves in fluvial, glacial, karst, arid, coastal and wetland profiles. It is a visual drainage hint, not a routed river network.
- `GeoMorphWaterBalance` converts event precipitation and snowmelt minus infiltration and evapotranspiration into cubic meters of runoff per cell. `GeoMorphHydrologyPlanner` samples the metric heightfield, runs priority-flood drainage and computes Strahler stream order. `GeoMorphErosionModel` estimates bounded erosion, sediment transport and alluvial deposition while conserving the sediment mass budget; coefficients remain uncalibrated. `GeoMorphDrainage` accepts externally reconciled spill heights; cross-tile orchestration and production river carving are still unfinished.
- `DensityPerfSampler` records the GeoMorph density stage and anchor-cache hit rate when diagnostics are enabled. This is instrumentation only; no performance result has been measured.

## DEM acquisition and evidence

1. Acquire an original projected metric DTM/DEM with a documented license. Keep the original file unchanged and crop a working sample of at most four million pixels.
2. Create metadata using `sample_metadata.schema.json` and the `sample_metadata.example.json` template. Record dataset, source URL, license URL, source SHA-256, sample ID, train/holdout split, DTM/DSM type and vertical datum.
3. For strict sea-relative eligibility, confirm the source is normalized to mean sea level, record the datum conversion source and an explicit integer datum offset. Unknown or unconverted datums are not eligible.
4. Run `measure_dem.py`. It records native pixel spacing, projected/geographic bounds, slope, signed and absolute curvature, multiscale roughness and directional semivariograms. It never invents sub-pixel detail.
5. Provide at least three independent training sites and two geographically independent holdout sites to `aggregate_samples.py`. It rejects overlapping sample bounds and preserves joint feature vectors. Its output is measured evidence, not a fitted runtime kernel.

Example:

```bash
python3 research/geomorph/measure_dem.py \
  --profile fold_mountains --dem data/fold_mountains/site01.tif \
  --metadata data/fold_mountains/site01.json \
  --out build/geomorph/site01.metrics.json

python3 research/geomorph/aggregate_samples.py \
  --profile fold_mountains --out build/geomorph/fold_mountains.evidence.json \
  build/geomorph/site01.metrics.json build/geomorph/site02.metrics.json
```

The second command requires at least three eligible training samples and two holdout samples, so the example is illustrative rather than a complete dataset.

## Performance acceptance targets — not measured

- Compare the same seeds, coordinates, JVM, machine and worldgen flags against the current generator.
- Target median and p95 generation time no worse than baseline ×1.05 and peak heap no worse than baseline ×1.10.
- Verify generation-order determinism, shared-edge height/slope continuity, no cross-tile hydrology leaks and no vertical scale changes.
- Keep the catalog off the per-voxel hot path. Cache collisions may cause recomputation but must never change output.

## Development status

The code-writing phase is separate from validation. CI now builds the dedicated preview preset, boots a real NeoForge server, generates and saves a distant chunk, and requires the GEOMORPH_METRIC runtime sampler to observe actual density calls. This is a server smoke test, not yet visual screenshot acceptance or a calibrated performance benchmark. Real DEM acquisition, physical calibration, holdout accuracy, cross-tile hydrology and full game acceptance remain open.

## Adaptive vertical generation (experimental)
Enable only for new isolated preview worlds with `-Drealscale.experimental.geomorph.verticalFill=true`. A conservative exact-column and aquifer-halo height envelope trims the vanilla doFill upper cell count while preserving the dimension, underlying solids, carvers, biomes and structure stages. Changed density graphs, structure references, blending, invalid samples or nonempty skipped sections fall back to the original loop. This first implementation skips only confirmed sky; deep solid section bulk fill and sparse cave evaluation are not yet implemented. Saved-world A/B parity and timings are required before any release enablement.

### Vertical-generation phase 2
The column cache now keeps all 256 columns of each resident 16x16 tile together. Default 32 tiles (8192 doubles); compact profiles use 16 tiles (4096 doubles), with exact coordinates and bit validity. Preliminary surface density is an explicit linear codec retaining the old arithmetic. With the same opt-in flag, the aquifer's preliminary height scan jumps directly to the candidate grid cell, verifies the strict threshold there and one cell above, and falls back if verification fails. The halo planner does not re-sample the 16 quart points already in the core. This is code-level optimization, not a measured speedup. Underground bulk filling and sparse cave carving remain separate work.

### Solid-cell short circuit (opt-in phase 3)
With verticalFill and solidCells JVM flags enabled, the existing exact core height samples also build conservative minimum elevations for each horizontal noise cell. Only a fully sampled cell at least two meters below its lowest column is eligible. The vanilla doFill loop bypasses cell cache fill, interpolation and material evaluation for those cells and still writes its configured default block through the original section/heightmap path. Other cells, carvers, surface rules and later features remain vanilla. The gate rejects structure references, blending, changed density graphs and ore veins. This is not palette-level bulk section filling and does not support a nonlinear 3D cave density router. CI requires all three fast paths to execute and persisted A/B parity before release. The new flag remains false by default.

The solid-cell worker state now reuses one small thread-local object instead of three independent thread-local values. Diagnostics count skipped cells locally and report at most 16 chunk summaries, rather than performing a shared atomic increment for every solid cell. Disabled solid-cell mode avoids these thread-local accesses. The proof is restricted to 4x4x4 preview noise cells. The vanilla per-block section writes remain in place.

### Local sky-cell classification (opt-in phase 4)
Set airCells=true in addition to verticalFill and solidCells. The existing 681-point core/halo pass also records each horizontal cell's own maximum and every possible central aquifer quart probe. Local air cells require a 64m margin plus one meter above the maximum of those bounds and sea level. A high summit outside a valley's candidate footprint no longer forces the valley to run density/material evaluation up to the summit's height. Missing or invalid data disables the local air path. This uses no extra terrain samples and no additional world cache; the transient planner is released on completion. Only the exact linear preview router is eligible. The vanilla loop still visits positions in local air cells but skips density cache fill, interpolation and material evaluation. Saved-region parity must pass before enabling by default.

### Worker-local anchor memo
The GeoMorph 72-profile engine now adds a 16-entry per-worker exact memo in front of its existing shared four-way atomic anchor cache. Neighboring 1:1 height samples frequently revisit the same 4096m regional anchor vertices. A local hit avoids four shared atomic slot probes; a local miss falls through to the unchanged cross-worker cache and deterministic anchor construction. Keys include the exact signed X/Z anchor coordinates. Collisions only evict a local entry. No terrain coefficient, seed, coordinate, or transition weight changes. The cache is per Engine and ThreadLocal, so worlds and worker threads cannot share entries. The memo is lazy and bounded.

### Precompiled profile-kernel flags
Each regional anchor now stores its three immutable kernel requirements (drainage-channel noise, second octave, cellular/radial field) when the anchor is first created. The per-sample shape function no longer repeats three profile/variant switch dispatches for every anchor contribution. The flags are derived from the existing canonical lookup methods, covered for all 72 profiles, and do not change any formula or sampling coordinate.

### Transition-matrix hot path
The inner morphology blend now reads the already validated, immutable 12×12 compatibility matrix directly. Public compatibility queries retain their argument validation; the internal hot path receives group IDs exclusively from the 72-profile catalog and no longer repeats four bounds checks per contributing anchor. A 12×12×12×49 support-parity test covers all valid group triples, zero-weight edges, and representative barycentric weights.

### Worker-local interpolation-triangle plan
The engine now keeps a 16-entry per-worker exact memo of the three regional anchors belonging to a 4096m interpolation triangle (lower/upper half stored separately). Once a worker enters a triangle, subsequent 1:1 height samples reuse the three immutable anchor references directly rather than performing three local-anchor lookups. The plan is scoped to one Engine and thread; exact signed triangle coordinates and half identity are checked on every hit. Collisions only evict a plan. Barycentric weights, support weights, shape functions, and final height arithmetic remain unchanged.

The triangle memo lazily resolves each of its three anchor vertices only when that vertex's smoothed barycentric weight is positive. This preserves the original edge behavior and avoids constructing unused neighbor anchors when a worker samples only a triangle corner or edge.

### Triangle-plan cache bank isolation and diagnostics
The worker-local triangle memo now uses separate lower/upper banks. Two halves of the same 4096m square therefore cannot evict each other; ordinary collisions only replace entries within the same half. Optional density diagnostics report triangle-plan hit rate separately from regional anchor hits. Added tests cover half-bank isolation, collision eviction and raw-bit-identical offsets under reversed traversal order.

### Exact cellular-site memo
Radial landform profiles now reuse the exact jittered feature-site coordinates for their 3×3 cellular neighborhoods. A bounded per-worker direct-mapped memo keys every site by the full world/anchor seed and signed lattice coordinates. Cache collisions only recompute the site; the original hash, jitter and distance arithmetic are unchanged. Capacity is 128 sites in balanced mode and follows the existing compact-memory profile. Diagnostics report hit rate. Tests compare raw double bits against an uncached reference across five seeds and 905 coordinates, including repeated cache eviction.

### Precompiled cellular-radial dispatch
Each anchor now precomputes whether its radial field uses cellular sites or the cheaper unit-cell radial field. The sample hot path no longer repeats the group-family check for every radial contribution. The flag is derived from the canonical radial-profile rules and verified across all 72 catalog entries.

### Precomputed solid-cell vertical cutoffs
The experimental solid-cell path now computes one exact highest-safe-cell cutoff for each horizontal noise cell after all 256 column samples are known. The first classification performs a small binary search using the original long-to-double safety predicate; subsequent selectCellYZ checks use a single integer comparison instead of recomputing vertical coordinates and floating-point bounds. New samples invalidate the prepared cutoffs. Randomized tests compare every cutoff against the original predicate over 25 terrain fields and 526 vertical cells per horizontal cell.

## Measured terrain signatures (current research tool)

The DEM measurement pipeline now records more than elevation and roughness:
- multi-scale topographic position index (TPI) and standardized TPI;
- ridge/upper-slope/midslope/lower-slope/valley/flat area fractions at each scale;
- profile and plan curvature;
- local relief range;
- multi-neighbor terrain ruggedness (TRI-style RMS height difference);
- directional semivariograms and multi-scale residual roughness.

TPI uses a square moving neighborhood with a metric radius. Its sign describes whether a point is higher or lower than its surroundings at that scale; the standardized form divides by local neighborhood standard deviation. These are measured signatures, not a complete geomorphon classifier and not proof of a physical erosion model.

The 72 catalog profiles remain unfitted candidates. Do not generate runtime coefficients from a single DEM tile or treat a high-resolution raster as globally representative.
