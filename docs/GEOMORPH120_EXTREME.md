# Test 21 — regional extreme landforms and bathymetry

Experimental new-world profile, layered on the unchanged 100 local kernels and
versioned Test 19 elevation transform. Existing serialized noise settings do not
opt into `extreme_catalog`; don't migrate old worlds to this graph in-place.

- 14 new terrestrial processes and 6 marine processes (120 distinct IDs total).
  Regional cell sizes 16384/32768 blocks, independent deterministic anchors.
  Quintic partition weights, process/scale compatibility and soft baseline
  support at mismatched neighbors. Local 100-model transition code unchanged.
  The 120×120 symmetric prior describes 7140 unordered pairs, but only its
  regional-regional portion is applied to the new overlay. It is not a mapped
  geological adjacency dataset.
- Raw elevation parameters are provisional. The 40 sampled real reference
  windows (28 Copernicus GLO-30 DSM, 12 NOAA ETOPO 2022 60-arcsecond) are in
  `research/geomorph/extreme120_reference_screen.json`; exact source URLs and
  grid hashes are retained. These are approximate analog centers and window
  statistics, not landform boundaries, hydrological routing or a fitted model.
  Initial screen-informed revisions reduce coulee, cataract, graben and fissure
  amplitudes and increase guyot/trench amplitudes. No held-out calibration of
  the 20 new kernels is claimed.
- Marine models do not cross the sea surface. Same independent depth budget
  (111 blocks), land caps 1840/3800 above the respective sea levels. Original
  cave composition, seasons integration, and settings UI retained.
- New GeoMorph presets delegate directly to native multi-noise through existing
  compatibility source. Native external biomes remain first; conditional
  fallback weights 55 external / 5 RealScale, remainder vanilla. This is not
  an observed global area fraction. GeoWonders biome override removed only
  from the new standard GeoMorph preset; old saved worlds keep their source.
- Landforms do not create new biome IDs. No claim of physical tectonics,
  simulated glaciers, exact 1:1 DEM reconstruction, routed rivers or
  independently measured marine profile shapes. Smoothness guarantees apply to
  quintic weights/noise lattice, not discrete block surfaces or all composed
  nonlinear functions.
- CI compiles the actual NeoForge module, tests prior kernels and new regional
  kernels, verifies JAR entries, and boots both presets on dedicated servers.
  An ordinary distant-route smoke test is not proof every extreme occurs in
  saved chunks or that all 7140 pairs are realistic in-game.
