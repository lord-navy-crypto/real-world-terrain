# RealScale — real-world terrain measurement and landform matching

## Scope

RealScale is a terrain, relief, geology and hydrology project. Its public world preset should preserve the selected biome source; landform types belong in the terrain model, not in dozens of new ecological biome IDs.

This document defines the measurement strategy for matching real landforms. It does not certify the current 72 candidate profiles as fitted algorithms.

## 1. Source data policy

Prefer bare-earth digital terrain models (DTMs) with documented horizontal resolution, vertical accuracy, coordinate reference system, vertical datum and licensing.

### Primary sources

- **USGS 3DEP 1-meter DEM / Seamless 1-Meter DEM (S1M):** high-resolution bare-earth terrain derived from lidar. Coverage is project-based and the nationwide seamless product is being populated incrementally. See [USGS 3DEP products and services](https://www.usgs.gov/3d-elevation-program/about-3dep-products-services) and [S1M product overview](https://www.usgs.gov/3d-elevation-program/new-product-3d-elevation-program-seamless-1-meter-digital-elevation-model-s1m).
- **USGS 3DEP 1/3 arc-second:** approximately 10 m ground spacing and broad U.S. coverage; suitable for regional and macro landform signatures, not 1 m detail. See the [USGS 1/3 arc-second DEM catalog](https://data.usgs.gov/datacatalog/data/USGS:3a81321b-c153-416f-98b7-cc8e5f0e17c3).
- **Copernicus DEM GLO-30:** global 30 m Digital Surface Model (DSM), including buildings, infrastructure and vegetation. Use as a macro reference only after recording its surface-model character; do not silently treat it as bare-earth DTM. See [Copernicus DEM product description](https://dataspace.copernicus.eu/explore-data/data-collections/copernicus-contributing-missions/collections-description/COP-DEM).

USGS 3DEP elevations are commonly referenced to NAVD88 in the contiguous United States. RealScale's strict sea-relative height contract requires a documented conversion to mean sea level (MSL); do not assume NAVD88 and local MSL are interchangeable. Record the conversion source and integer datum offset in sample metadata.

### Resolution rule

A 30 m DEM does not contain 1 m terrain detail. Resampling it to 1 m creates more pixels, not more information. Use each source only for scales supported by its native spacing. A future hybrid model may combine a coarse global macro surface with local high-resolution detail where measured DTM data exist, but must retain provenance and avoid false precision.

## 2. Landform recognition

Real landforms should be recognized from measured geometry and process context, not only from labels or hand-tuned noise.

### Multi-scale topographic position

For a point with elevation (z_0), the topographic position index is:

\[
TPI_r = z_0 - \overline{z}_{N(r)}
\]

where \(\overline{z}_{N(r)}\) is the mean elevation in a neighborhood of radius \(r\). Positive values identify locally elevated positions such as ridges; negative values identify valley positions. Values near zero can represent flats or uniform slopes, so slope and curvature must be considered jointly.

RealScale records TPI at multiple metric radii and standardizes it by local neighborhood standard deviation. Scale is essential: a small radius can identify a spur or hollow, while a larger radius can identify a mountain ridge or regional basin.

### Landform elements

The current TPI signature distinguishes:
- ridge / peak;
- upper slope;
- midslope;
- lower slope;
- valley;
- flat.

This is a practical slope-position signature, not a full geomorphon classifier.

### Geomorphons and geometric texture

Jasiewicz and Stepinski's geomorphons method recognizes landform elements through ternary line-of-sight patterns in a DEM. The method is a useful next-stage reference for separating peaks, ridges, shoulders, spurs, slopes, hollows, footslopes, valleys, and depressions. See [Jasiewicz & Stepinski (2013), DOI 10.1016/j.geomorph.2012.11.005](https://doi.org/10.1016/j.geomorph.2012.11.005).

Iwahashi and Pike's DEM classification combines slope gradient, local convexity and surface texture, and emphasizes empirical calibration of classes. See [Iwahashi & Pike (2007), USGS publication](https://pubs.usgs.gov/publication/70029913).

RealScale should not claim to implement either complete method merely because it calculates TPI and curvature. Full geomorphon recognition remains a separate research task.

## 3. Terrain feature vector

The offline DEM measurement pipeline records:

| Metric | What it measures | Terrain uses |
|---|---|---|
| Elevation quantiles and local relief | Height distribution and local relief range | plateau, basin, escarpment |
| Slope | Gradient magnitude | cliffs, mountain faces, plains |
| Profile curvature | Curvature along steepest descent | convex/concave hillslopes |
| Plan curvature | Curvature across the slope | convergent/divergent flow |
| Multi-scale TPI | Relative elevation at several neighborhood radii | ridges, valleys, slope positions |
| Local relief | Maximum-minus-minimum elevation in a local window | dissected terrain, mesas, ravines |
| TRI-style RMS differences | Local surface ruggedness at multiple cell offsets | talus, rough bedrock, smooth plains |
| Directional semivariograms | Directional spatial correlation and anisotropy | fold axes, dune fields, glacial lineations |
| Multi-scale residual RMS | Terrain texture after removing broad relief | microrelief and surface roughness |

These metrics are descriptive signatures. They do not by themselves identify tectonic history, rock type, erosion rate or sediment supply.

## 4. Process-aware terrain model

The 12 process groups and 72 candidate profiles should be developed in stages:

1. **Tectonic relief:** folded ranges, fault-block ranges, plateaus, rift basins and escarpments.
2. **Fluvial erosion:** V-shaped valleys, incised canyons, slot canyons, gorges and terraces.
3. **Fluvial deposition:** meanders, floodplains, levees, alluvial fans and deltas.
4. **Glacial erosion and deposition:** U-shaped valleys, cirques, arêtes, fjords, moraines, drumlins and eskers.
5. **Volcanic terrain:** shield volcanoes, stratovolcanoes, calderas, cinder cones and lava plateaus.
6. **Karst:** dolines, poljes, tower karst and karst gorges.
7. **Aeolian and arid terrain:** dunes, yardangs, badlands, pediments, playas, inselbergs and wadis.
8. **Coastal and cold-region terrain:** cliffs, beaches, barrier islands, tidal flats, peat bogs, patterned ground and pingos.

A profile should become runtime-eligible only after independent training regions, geographically independent holdout regions, source provenance, and measured fit/error bounds are available. Until then, it remains `candidate_unfitted`.

## 5. Terrain generation architecture

Use separate scales rather than increasing every noise frequency:

- **Macro:** continental relief, mountain belts, plateaus, basins and ocean-floor geometry.
- **Meso:** ridges, valleys, glacial troughs, canyons, volcanic edifices and dune systems.
- **Hydrology:** watershed divides, flow accumulation, stream order, floodplains, alluvial fans and delta geometry.
- **Micro:** measured slope texture, rock exposure, scree, terraces and small channels, only at scales supported by the source data.
- **Subsurface:** stratified rock, aquifers and caves; these are modeled independently from the surface DEM because a surface DEM does not reveal underground geology.

The 72 profiles should select and parameterize terrain processes. They should not create new biome IDs. Biome selection remains delegated to the underlying Minecraft or mod-provided biome source.

## 6. Validation gates

- Preserve native DEM resolution and source SHA-256.
- Record CRS, horizontal spacing, vertical datum, DTM/DSM type and accuracy metadata.
- Convert vertical datum to MSL with a documented transformation before using the sample for sea-relative height fitting.
- Keep train and holdout sites geographically independent.
- Measure shared-edge elevation, slope and curvature continuity.
- Validate river drainage and sediment routing across tile boundaries.
- Compare runtime density and saved Anvil heightmaps against the measured target, not only rendered screenshots.
- Keep all terrain algorithms deterministic under chunk-order changes.
- Do not promote a profile based on visual resemblance alone.

## References

- USGS, [About 3DEP Products & Services](https://www.usgs.gov/3d-elevation-program/about-3dep-products-services).
- USGS, [3DEP Seamless 1-Meter DEM (S1M)](https://www.usgs.gov/3d-elevation-program/new-product-3d-elevation-program-seamless-1-meter-digital-elevation-model-s1m).
- USGS, [1/3 arc-second DEM catalog](https://data.usgs.gov/datacatalog/data/USGS:3a81321b-c153-416f-98b7-cc8e5f0e17c3).
- Copernicus Data Space, [Copernicus DEM product description](https://dataspace.copernicus.eu/explore-data/data-collections/copernicus-contributing-missions/collections-description/COP-DEM).
- Jasiewicz, J. & Stepinski, T.F. (2013), [Geomorphons—a pattern recognition approach to classification and mapping of landforms](https://doi.org/10.1016/j.geomorph.2012.11.005).
- Iwahashi, J. & Pike, R.J. (2007), [Automated classifications of topography from DEMs](https://pubs.usgs.gov/publication/70029913).
- Lindsay, J.B., Cockburn, J.M.H. & Russell, H.A.J. (2015), [An integral image approach to performing multi-scale topographic position analysis](https://doi.org/10.1016/j.geomorph.2015.05.025).
