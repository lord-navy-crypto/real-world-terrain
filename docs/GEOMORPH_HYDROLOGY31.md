# Test 31 — regional hydrology V3; longer contributing paths and weighted runoff
Baseline 6784c287ed65ddbcb34018b4ce1fbc94b6551e51. Two new world noise-setting
IDs select V3; V1 and V2 IDs and algorithms remain intact.

- Preserves the V2 128-block lattice, radius-3 minimax spill conditioning,
  24-block fill cap, eight-edge equal-height outlet search, and ocean guard.
- Extends contributing path horizon from 16 to 48 D8 edges, 6144 blocks
  orthogonally and up to about 8689 diagonally. The contribution is still
  finite; it is not a global basin or exact total catchment area.
- Binary-lift each land source to its 49th downstream node; subtract its
  contribution there, then propagate signed count and fixed-point runoff
  through a topological ordering. Exact equivalence to explicit bounded
  walks, including in branched networks and at ocean terminals. Complexity
  O(N log H) rather than O(N H); actual cold construction includes terrain
  sampling and conditioning. Halo accounts for the entire bounded dependency.
- Derive dimensionless runoff weight (1024 units = one equivalent source
  cell) from seeded humidity and temperature proxies. The dry/wet response
  is bounded and deterministic, not measured precipitation or discharge.
  All terrestrial nodes still contribute to the geometric count; that count
  gates channel initiation. Width and depth increase with weighted runoff,
  with caps of 34 and 12 blocks; terminal pool width cap is 40 blocks.
  Power-law hydraulic geometry is inspired by Leopold & Maddock, USGS PP252
  (1953), doi:10.3133/pp252; coefficients/caps are game tuning, not calibration.
- Cache 256 immutable raw tiles of 16x16 heights and runoff weights, with
  8 current drainage plans and thread-local recent references. Increased
  halo trades memory and cold-start cost for longer exact reachability.
  No global precomputation or chunk-generation-order dependency.
- The existing aquifer and both sea-relative presets use the same V3
  sample for terrain and water band. No global lake inundation, seasonal
  hydrology, sediment model or climate-measured discharge is claimed.
  Fixed finite path windows can still decrease estimated downstream flux
  as distant inputs expire. New worlds only; do not switch old noise IDs.

Tests: independent brute-force bounded walks over whole plans; 49-node slope,
different wet/dry weights, signed seams with weighted totals, eviction,
ocean preservation and closed deep basin; legacy Java suite and real servers.
