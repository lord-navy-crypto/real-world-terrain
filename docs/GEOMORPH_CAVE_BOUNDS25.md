# Test 25: exact lazy cave-component horizontal bounds
Base Test 24: 8bf7f474d5b0d79de13f4e729b63c9f72f3ba2be.

The first three distinct column-cache misses in a region use the existing broad phase.
On the fourth miss, cache exactly the same conservative horizontal bounds for the
active halls, tunnels and shafts in five primitive arrays (47 entries each).
Masks, height bands, warp margins, edge sentinel, tunnel and hall math are unchanged.
Region eviction resets both the miss counter and bounds count. Eight fixed snapshots
per worker retain at most 15,040 bytes of extra array payload, plus array headers.
No terrain data, biome rules, elevation mapping, spawn, seasons or client pacing change.

Java 21 source-launcher synthetic benchmark, median of seven repetitions:
| Workload | Queries | Test 24 (ms) | Test 25 (ms) |
|---|---:|---:|---:|
| Horizontal raster across five regions | 1000000 | 101.179 | 58.341 |
| Repeated columns (64 samples each) | 1000000 | 9.641 | 8.711 |
| Widely dispersed random columns | 80000 | 239.073 | 240.954 |

Random workload includes region loading; sub-1% median regression in this run
is not evidence of a meaningful improvement or guarantee of no regression.
These are mask-query timings, not server chunk generation or client FPS.
A prior eager variant showed larger random-access overhead and was rejected.
Regression checks compare masks and raw strength against the full Test 24 implementation
at 405800 coordinates, including concurrent workers and hot/cold region eviction.
Additional benchmark parity checks compare 300000 masks.
