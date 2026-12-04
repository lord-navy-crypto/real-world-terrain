# GeoMorph 72 — offline terrain research catalog

GeoMorph 72 is a **research-only** catalog and DEM measurement pipeline. It is not a production Minecraft density generator, does not add biome IDs, and does not change any public world preset.

## Catalog status

- 72 candidate landform profiles in 12 process groups.
- Every profile is marked candidate_unfitted.
- Prototype coefficients are explicitly authored placeholders, not DEM-derived parameters.
- No profile is runtime-verified. A visual resemblance or a successful server boot is not a calibration result.

The catalog is a taxonomy and research queue, not a promise that 72 complete terrain algorithms already exist.

## Measurement pipeline

measure_dem.py records a provenance-checked metric signature from a projected DEM/DTM:

- elevation quantiles and local relief;
- slope, Laplacian, plan curvature and profile curvature;
- multi-scale TPI and standardized TPI;
- ridge/upper-slope/midslope/lower-slope/valley/flat area fractions;
- local relief and TRI-style RMS differences at multiple scales;
- multi-scale residual roughness and directional semivariograms.

TPI is a scale-dependent slope-position measure. It is not the full geomorphons method. The current tool does not claim to simulate tectonics, erosion, glacial flow or sediment transport.

## Data and provenance

Prefer bare-earth DTM data with known native resolution, horizontal CRS, vertical datum, quality metadata and license. USGS 3DEP 1-meter lidar-derived bare-earth DEMs are useful where coverage exists; the 1/3 arc-second product is approximately 10 m. Copernicus GLO-30 is a DSM containing vegetation and buildings and should be treated as macro reference data, not bare-earth detail.

Every sample records its source URL, license URL, source SHA-256, DTM/DSM type, native spacing and datum. Sea-relative fitting requires a documented conversion to MSL. Never infer a datum offset or invent 1 m detail by upsampling a coarse raster.

## Run the tests

    pip install -r research/v1.1/requirements.txt
    python3 research/geomorph/geomorph_contract.py
    python3 -m unittest discover -s research/geomorph -p 'test_*.py' -v

## Measure a sample

    python3 research/geomorph/measure_dem.py --profile fold_mountains --dem data/fold_mountains/site01.tif --metadata data/fold_mountains/site01.json --out build/geomorph/site01.metrics.json

Aggregate independent samples:

    python3 research/geomorph/aggregate_samples.py --profile fold_mountains --out build/geomorph/fold_mountains.evidence.json build/geomorph/site01.metrics.json build/geomorph/site02.metrics.json

Aggregation requires at least three eligible training sites and two geographically independent holdout sites. This evidence pipeline measures distributions; it does not fit or certify runtime coefficients.

## Promotion gates

A candidate profile can be considered for runtime work only after:
1. multiple independent training sites;
2. geographically independent holdout sites;
3. known datum and native resolution;
4. measured error bounds for elevation, slope, curvature and landform-position signatures;
5. shared-edge continuity and deterministic generation tests;
6. a same-seed performance comparison against the current generator.

Until then, keep all profiles out of the production per-voxel hot path.
