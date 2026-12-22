# Test 29 — regional hydrology V1

Base Test 28 f100be5b1912f0657251da9078340bbb85c50fb6.
Both public GeoMorph 120 presets now select separate versioned noise settings;
the previous 120-extreme settings and all 100+20 landform kernels remain
available to saved worlds. No change to dimension heights, sea level,
season handling, biome delegation or the cave codecs.

## Model
- Sample the real uncarved, mapped GeoMorph height signal on a world-aligned
  128-block raster; D8 neighbors follow the steepest strictly descending slope,
  flat/closed depressions are terminals, ocean nodes drain at sea level.
- Count terrestrial source cells within 16 upstream edges (2048 blocks
  orthogonally; diagonal travel can be longer). Tile halo is 20 raster nodes:
  enough for the complete finite dependency of each queried edge. No state from
  neighboring chunk generation; strict descent excludes cycles.
- Channels begin at two contributing cells; interpolated contributing area sets
  width and bed depth. Every terrestrial receiving node therefore has an outgoing
  channel if it has a downhill neighbor. Local sinks form bounded pools.
- Smooth cross section and overlapping tributary influence, transition to the
  original terrain at the corridor limit, keep offshore bathymetry unchanged.
  The waterline is derived from the same routed node elevations in the same
  nonlinear mapped vertical coordinate as the terrain. Aquifer insertion is
  restricted to negative-density voxels in the exact computed river band,
  above sea level; the normal global aquifer remains responsible elsewhere.
- Bounded 8-plan LRU per density instance, thread-local recent-plan reuse,
  bounded 256-column water-band cache per NoiseChunk. The experimental extended
  all-air cell shortcut is not used for hydrology-enabled NoiseChunks because
  the original proof assumes a fixed sea-level fluid picker.

Reference method: USGS pfdf Watershed Module
https://ghsc.code-pages.usgs.gov/lhp/pfdf/guide/watershed/watershed.html
and USGS OFR 2012-1077 https://pubs.usgs.gov/of/2012/1077/pdf/ofr2012-1077.pdf.
This is a bounded procedural drainage network, NOT a fully conditioned global
DEM, catchment discharge simulation, or calibrated river bed model. No rainfall,
seasonal discharge, sediment transport, global spill routing, meanders, lake
outlet solving, or delta deposition is claimed. On steep/coarse terrain the
interpolated corridor may cut or raise local banks and overlapping junctions
can modify the water surface; inspect in-game and validate before stable release.

## Verification
Java: descent, finite accumulation parity across signed tile boundaries,
cache eviction, ocean preservation, sink, flat surface and sea-relative band.
Dedicated Minecraft CI: both versions and multiple seeds/spawn modes,
three distant chunks per world; logged aquifer-generated river candidates
must be verified as actual water blocks using RCON and save-all flush.
