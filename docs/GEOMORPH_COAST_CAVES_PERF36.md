# Test 36 — exact hydrology cache, coastal/geologic roadmap

Baseline Test 35 (3ee0be67). Keep all existing worldgen preset files, height
mapping, hydrology version and spawn search unchanged. No migration of old
worlds. This is the performance-first stage, not a new geological terrain model.

## Implemented
* Per-engine bounded completed-plan LRU plus in-flight same-key coalescing in
  Hydrology31 raw tiles and routing plans, and Hydrology32 lake plans.
  Compute outside the monitor; wait outside the monitor; no new executor.
  Exceptions are not retained. Existing thread-local last-plan paths retained.
* Exact per-column terrain and packed water-band reuse via the existing
  thread-local tile memo. Water storage lazy (8 additional bytes per cached
  column, at 32 tiles 64 KiB per populated memo, configurable); tile tags
  and validity prevent stale data after eviction. No approximation.
* Regression for Test 35's extended seed 314159, requested altitude 300:
  lake stage -1652, points (23296,-82176) and (23136,-82304). Inspect the
  actual saved Anvil block column on failure; do not waive the water gate.
* Tests: concurrent coalescing, exact plan identity/source count, eviction,
  exception recovery, tile isolation.

## Next terrain revision (not implemented in Test 36)
Existing catalog includes fjords, sea cliffs, river deltas, coastal lagoons,
dunes, submarine canyons, abyssal terrain and volcanic/karst profiles.
Prefer improving coupling instead of adding duplicate profile names.
* Coast: coherent glaciated valleys/rias; coast-normal cliff slopes and
  abrasion platforms; deposition-linked deltas; barrier dunes and lagoons;
  shelf-to-slope continuous bathymetry; incised submarine canyons whose
  downstream direction agrees with slope; deep basin gradients.
* Cave geology: weighted lithology and soluble carbonate regions; volcanic
  tube probability from lava-flow proxy; bounded underground drainage and
  surface-river sinking/resurgence; groundwater head and saturation with
  actual fluid tests; highland fracture orientations and strata.
  Maintain existing cave systems, vertical guards and vanilla/mod biome
  authority. New shape-changing models must use new versioned presets.
* Performance remaining: profile high-altitude columns, cross-system
  cave/terrain reuse with memory limits, exact spawn search latency,
  scheduler throughput and long-session heap/GC. Measure p50/p95/p99 chunk
  latency, CPU, allocation rate and determinism using matched seeds.
  No blanket claim of FPS improvement from the isolated cache test.

Reference starting points: NOAA National Centers for Environmental Information
bathymetry (ETOPO); National Park Service cave and karst educational material.
These guide future morphology calibration, not a claim of a DEM fit.
