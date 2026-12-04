# GeoMorph 72 — offline terrain research and calibration toolkit

GeoMorph 72 is a **research-only** catalog, DEM measurement pipeline and growing set of process-specific reference algorithms. It is not yet a production Minecraft density generator, does not add biome IDs, and does not change any public world preset.

## Catalog status

- 72 candidate landform profiles in 12 process groups.
- Every catalog profile remains candidate_unfitted unless its own evidence and runtime gates are met.
- Historical prototype coefficients are explicitly authored placeholders, not DEM-derived parameters.
- No catalog profile is runtime-verified. A visual resemblance or successful server boot is not a calibration result.

The catalog is a taxonomy and research queue. It is not a claim that 72 complete, independently calibrated terrain algorithms already exist.

## Research modules

### DEM measurement and evidence

measure_dem.py records a provenance-checked metric signature from a projected DEM/DTM:

- elevation quantiles and local relief;
- slope, Laplacian, plan curvature and profile curvature;
- multi-scale TPI and standardized TPI;
- ridge/upper-slope/midslope/lower-slope/valley/flat area fractions;
- local relief and TRI-style RMS differences at multiple scales;
- multi-scale residual roughness and directional semivariograms.

TPI is a scale-dependent slope-position measure. It is not the full geomorphons method. Measurement describes terrain; it does not by itself simulate tectonics, erosion, glacial flow or sediment transport.

### Hydrology reference model

hydrology.py adds an offline DEM network:

- Priority-Flood depression filling;
- NoData-aware outlets;
- deterministic D8 routing and cycle-free flat routing;
- contributing cell count and area;
- Strahler stream order and area-threshold channel extraction.

This is a single-flow-direction reference implementation. It is not yet a multiple-flow-direction, sediment-transport or river-incision solver. See HYDROLOGY.md.

### Process-specific landform kernels

process_kernels.py currently contains three distinct geometric kernels:

- V-shaped fluvial valley with an oriented thalweg and optional meander centerline;
- U-shaped glacial valley with a finite-width floor;
- asymmetric aeolian dune train with a steeper lee slip-face approximation.

fit_process_kernels.py can fit selected V- and U-valley parameters to one training raster. It reports RMSE, MAE, p95 absolute error and R². It does not fit all 72 catalog profiles, infer missing resolution, or certify physical realism. Axis orientation and the fluvial meander wavelength are explicit inputs. See PROCESS_KERNELS.md.

### Additional process-shaped landforms

advanced_landforms.py currently adds deterministic geometry templates for:

- volcanic edifices with crater depressions and raised rims;
- karst dolines with bowl and annular rim geometry;
- alluvial fans with diverging distributary-channel cuts;
- coastal terraces with multiple risers and a wave notch;
- wind-aligned yardang ridges and grooves.

These extend the reference library but are not complete process simulations or DEM-calibrated production profiles. See ADVANCED_LANDFORMS.md.

### Real DEM acquisition

acquire_copdem_target.py acquires declared Copernicus GLO-90 tiles, crops target windows, reprojects to metric UTM, and records both original and measurement-raster hashes. The six current macro targets cover Himalaya, Grand Canyon, Yosemite, Hawaiʻi, Guilin and the Namib. GLO-90 is a DSM at nominal 90 m, not a bare-earth DTM; it is macro-reference data only and is never marked MSL-normalized. See DEM_ACQUISITION.md.

The opt-in GeoMorph GLO-90 acquisition workflow uploads raw tiles, projected samples and metric signatures as Actions artifacts. It does not commit source rasters to the repository.

### Structural geology reference fields

structural_geology.py provides:

- oriented fold trains with axial warp;
- finite fault offsets with damage-zone transitions and tip taper;
- structural horizons composed from regional dip, folds and faults;
- depth-to-stratigraphic-unit mapping from explicit layer thicknesses;
- a saturated/permeable lithology mask from unit conductivity and a supplied water table.

These are geometric reference fields, not stress mechanics, a groundwater-flow solver, or Minecraft block-placement code. See STRUCTURAL_GEOLOGY.md.

## Data and provenance

Prefer bare-earth DTM data with known native resolution, horizontal CRS, vertical datum, quality metadata and license. USGS 3DEP 1-meter lidar-derived bare-earth DEMs are useful where coverage exists; the 1/3 arc-second product is approximately 10 m. Copernicus GLO-30 is a DSM containing vegetation and buildings and should be treated as macro reference data, not bare-earth detail.

Every sample records its source URL, license URL, source SHA-256, DTM/DSM type, native spacing and datum. Sea-relative fitting requires a documented conversion to MSL. Never infer a datum offset or invent 1 m detail by upsampling a coarse raster.

## Run the tests

~~~bash
pip install -r research/v1.1/requirements.txt
python3 research/geomorph/geomorph_contract.py
python3 -m unittest discover -s research/geomorph -p 'test_*.py' -v
~~~

## Measure a sample

~~~bash
python3 research/geomorph/measure_dem.py --profile fold_mountains --dem data/fold_mountains/site01.tif --metadata data/fold_mountains/site01.json --out build/geomorph/site01.metrics.json
~~~

Aggregate independent samples:

~~~bash
python3 research/geomorph/aggregate_samples.py --profile fold_mountains --out build/geomorph/fold_mountains.evidence.json build/geomorph/site01.metrics.json build/geomorph/site02.metrics.json
~~~

Aggregation requires at least three eligible training sites and two geographically independent holdout sites. The aggregation pipeline measures distributions; the process-kernel fitter separately estimates selected geometry parameters from a training raster. Neither tool marks a profile as validated automatically.

## Promotion gates

A candidate profile can be considered for production runtime work only after:

1. multiple independent training sites;
2. geographically independent holdout sites;
3. known vertical datum and native resolution;
4. measured error bounds for elevation, slope, curvature and landform-position signatures;
5. shared-edge continuity and deterministic generation tests;
6. a same-seed performance comparison against the current generator;
7. actual NeoForge server generation, Anvil save and reload verification.

Until then, keep experimental kernels out of the production per-voxel hot path. RealScale remains terrain-first and biome-neutral: these research modules do not register or inject ecosystems.
