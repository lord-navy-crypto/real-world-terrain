# Test 24 — client upload pacing
Base: Test 23 (97849a2bb11659b1d9356a462deeef4794144d00).
No terrain, cave, biome, sea level, preset geometry, spawn, or season changes.
The upload budget remains opt-in; default Balanced uses vanilla uploads.
- Count at most 64 pending entries for the mode-aware threshold, with vanilla size fallback when the bridge is absent. No polling or queue mutation.
- Sample diagnostic queue and JVM heap readings at 100 ms intervals while preserving the frame governor's per-frame updates. Sampled maxima can miss short-lived peaks.
- Avoid building a FramePlan per frame; identical domain and multiplier logic.
- Keep FIFO, synchronous drains and transition/menu fallbacks.
- Rejected a column memo last-hit optimization: vertical sampling improved but raster scanning regressed substantially.
Synthetic local Java 21 benchmark: fixed ConcurrentLinkedQueue, median of five repetitions, 20,000 calls per repetition. Old full size versus threshold probe, milliseconds:
| Pending | Old | New |
|---:|---:|---:|
| 32 | 1.452 | 1.350 |
| 256 | 7.604 | 2.197 |
| 2048 | 63.261 | 2.043 |
| 8192 | 259.809 | 2.227 |
These are queue-query microbenchmarks, not FPS, server throughput or real client measurements. Concurrent iteration is weakly consistent and the cap is on returned entries, not internal queue nodes. Physical-client injection and frame-time testing remain necessary.
