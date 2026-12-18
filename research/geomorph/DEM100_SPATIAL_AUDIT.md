# GeoMorph 100 spatial audit (Test 18)

This release revisits all 100 kernels; it does **not** certify all 100 landforms. Source data:
- Copernicus GLO-30 public 2021 DSM (https://registry.opendata.aws/copernicus-dem/): previous 200 windows become training; 200 new planned nearby spatial audit windows, 196 successful (396 total). Nearby offsets are nonoverlapping within accepted profiles, not new independent geologic regions. Coordinates are candidate analogs rather than field-mapped polygons.
- USGS 3DEP 1m project DEM (https://data.usgs.gov/datacatalog/data/USGS:77ae0551-c61e-4979-aedd-d797abdcde0e): 19 targeted project attempts, 10 successful profiles, 20 windows at 4m output spacing; 9 unavailable. The georeferenced 1m source and sample hashes are recorded. The two windows per site are 512m apart.
- JRC Global Surface Water historical occurrence v1.4 (1984–2021, not latest v1.5; https://global-surface-water.appspot.com/download): 66 historical training and 66 spatial audit windows successfully sampled, 132 total. Use as a dry-land mask, not a water depth measurement.

## Actual results
- 4,666 macro parameter pairs evaluated using 5 deterministic seeds/orientations and runtime-like jitter, 23,330 actual Java grids (95,559,680 heights). Four-window screening: 14 provisional macro changes.
- Dry-land mask screen uses JRC occurrence <10% and >=45% usable land with enough valid neighboring samples, excludes water from slope, relief and elevation differences. Two additional provisional land-only macro parameters: inland_delta and oxbow_lakes. Neither water connectivity nor bathymetry is calibrated. 
- On these 16 adopted macro changes, average audit mean absolute log metric error 1.178338 to 0.378385 (67.89% reduction; chosen subset only, not global accuracy). Training 1.131530 to .363505. The metrics describe land surface relief and slope, not exact geographic reconstruction.
- Fine pilot: 1,400 generated 4m grids; only sinkhole_chains passes both 256m windows. Micro amplitude .6 -> .3m; authored wavelength 24 -> 72m. Not a full sinkhole shape validation.
- 25 distinct profiles have a provisional accepted change across Test 17 and Test 18 (including overlapping changes); two older Test 16 pilot fits were already present, one overlaps this set. Most profiles still need better independent labeled or high-resolution data. For rejected candidates, parameters are retained rather than forcing a fit.
- New shared macro sample spacing guard checks explicit secondary octave, dune harmonics and distributary fan lobe frequencies; at least 6 density samples per explicit period, 4m density lattice. Nonlinear functions are not strictly band-limited. It prevents subgrid macro wavelength in patterned ground. All 100 are subject to the policy. Original settings remain compatible and unchanged visually (bit-exact shared transition fast path).
- Same-group blend fast path: no intergroup bridging is needed; 16,384 double results bit exact, benchmark 21.139 ->18.570 ns/call (1.1384x speedup on local mixed 50% homogeneous workload, not game FPS).

## Repeatability
make_spatial_audit.py generates spatial_audit_sites_100.json; sample_dem100.py writes source and SHA-256 for each window; GeoMorphWideExport.java exports Test 17 centered Java grids, fit_spatial100.py selects on original train data only (audit gates). sample_surface_water.py --masks exports JRC water occurrence grids and hashes; fit_land_surface100.py uses masked DEM metrics. sample_usgs1m.py retrieves named 1m USGS project tiles and aggregates windows; GeoMorphFineExport.java takes CSV profile,amplitude,wavelength from spatial selected values and exports 4m grids; fit_fine100.py tests curvature statistics. The new coefficients and resolution policy activate only via distinct spatial preset IDs.

Source snapshots and per-profile evidence are checked into the repository. Exact recorded source windows can be reproduced from retrieval scripts; failed attempts stay explicitly recorded.
