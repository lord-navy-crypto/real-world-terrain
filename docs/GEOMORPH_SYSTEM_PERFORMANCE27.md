# Test 27 — system performance pass
Base Test 26: 111e35fd8750767a95bc8bd58cfa8f93738e2634.
No changes to world data, terrain model, elevation mapping, seasons, spawn or
existing upload budget. Review includes terrain column memo, cave V2, biome cache,
diagnostics, and render exposure classification. The proposed terrain-column
micro-optimization was rejected (vertical regression).

- Expanded cave V2: exact lazy short-valued integer height mask after 64 qualifying
  height queries per region. Keep original +/-2 margin, fallback for out-of-range
  heights, exact original component strength, geometry and warp checks. Recent
  region reuse, selected-bit iteration, and empty-tier bypass. Eight regions per
  worker, at most 25,680 additional height-mask payload bytes plus headers.
  Low-memory profiles skip the height arrays. No global cache growth.
- Resolved biome cache: mix packed X, Y and Z independently instead of folding
  correlated bit fields; same exact key, value, hit validation, sampler invalidation
  and capacities. The native biome choice is not changed.
- Diagnostic reporting: preserve all actual samples, histogram and counters;
  throttle only intermediate console reports to one per stage per 30 seconds;
  final shutdown report retained. Avoid redundant maximum CAS and sum.
- Client: if classifier is already in TRANSITION, skip freshness reads that
  could only return TRANSITION. No changes to render distance or upload queue.

Java 21 local synthetic median of six alternating repetitions after warmup
(Balanced-like cache profile, profiling counters stubbed disabled):
| Cave V2 pattern (589824 queries) | Test 26 ms | Test 27 ms |
|---|---:|---:|
| Vertical | 7.1295 | 6.038 |
| Interleaved | 15.9915 | 15.1045 |

Biome cache, same 2048 slots, 500000 queries:
| Pattern | Test 26 misses | Test 27 misses | Test 26 ms | Test 27 ms |
|---|---:|---:|---:|---:|
| Raster, working set exceeds cache | 500000 | 498008 | 5.441 | 5.4995 |
| Neighbor-ray revisits | 370073 | 112522 | 3.9445 | 4.1675 |
| Random | 484234 | 484404 | 5.181 | 4.1205 |

The neighbor-ray improvement is fewer underlying expensive resolutions, not a
measured whole-biome runtime reduction. Cache-only lookup costs can regress slightly.
These microbenchmarks are not actual Minecraft FPS or overall generation throughput.
Real-server matrix and full package regression tests are separate.
