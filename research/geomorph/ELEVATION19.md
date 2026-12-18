# Test 19 – versioned adaptive elevation

The two GeoMorph menu entries select new noise settings; old noise-setting IDs and
codec defaults are retained. New worlds only; do not change a saved world's generator.
Normal: min Y -64, height 2096, top exclusive 2032, sea Y 63.
Extended: min Y -2032, height 4064, top exclusive 2032, sea Y -1905.
Both have 127 blocks below sea. Land caps 1840/3800 m above sea leave
headroom. Ocean cap 111 m leaves at least 16 blocks nominal floor margin.
Sea-relative height signals are already mapped before adding the vertical gradient;
Extended preliminary density skips legacy 2.1x amplification only for this graph.
Legacy cave topology is unchanged, not an inverse of this mapping.

For altitude h>=0, retain h through threshold T=1000/2200, then
T+(cap-T)*tanh((h-T)/(cap-T)). For depth d>=0 retain d through 12,
then 12+29*tanh(.99*(d-12)/29)+70*tanh(.01*(d-12)/70).
These maps are monotone, C2 at joins, identity near sea and bounded.
Highland datum and ocean shelf/rise/basin potential are procedural heuristics,
not fitted absolute elevation or ocean surveys. The ocean model is driven by
continentalness; no geographically validated shelf widths, seamounts, trench
positions or marine sediment reconstruction. Existing 100 shape coefficients
are retained, with symmetric pairwise process/scale weights and bounded smooth
intermediate heights on the existing quintic cell partition. No claim of C2
for intrinsically nonsmooth shape kernels or final block quantization.
Adjacency is a prior, not a globally surveyed geology map.

## Real-world data audit
Reproduce using audit_elevation19.py and the retained Test18 raw windows.
396 / 400 GLO-30 DSM windows checked against SHA256; 132 JRC surface-water
windows and 20 USGS 1m-derived 4m windows checked. All 100 landform records
covered, four unavailable DSM windows explicitly retained as missing.
Projection of actual source window heights measures theoretical mapping impact,
not correlation between a new Minecraft location and Earth. Source vertical
datums are not harmonized; no claim of exact 1:1 absolute elevations.
Existing Test18 calibration decisions preserved rather than fitting again to
the same holdouts. Marine data still requires NOAA ETOPO/GEBCO sampling;
no new independent geographic test regions or season/vegetation calibration.
Data source references:
- Copernicus DEM GLO-30 https://dataspace.copernicus.eu/explore-data/data-collections/copernicus-contributing-missions/collections-description/COP-DEM
- JRC Global Surface Water https://global-surface-water.appspot.com/
- USGS 3DEP https://www.usgs.gov/3d-elevation-program
- NOAA ETOPO 2022 https://www.ncei.noaa.gov/products/etopo-global-relief-model
- GEBCO https://www.gebco.net/data-products/gridded-bathymetry-data
