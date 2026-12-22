# Test 26: exact interior column fast path
Base Test 25: 65c523cf9a979d3eb5e69a3eefed45f2e1733b70.

Reuse the already populated last-column cache for height masks, without repeating
cell modulus/division and region lookup. Reuse the same region for strength only
when the exact X/Z source matches the recent interior column and the finite warp is
inside the existing limits. Edge sentinel, unsupported warp, nonfinite input, and
region-switch paths retain the legacy evaluation. Skip whole empty groups of
hall/passage/shaft/artery bits without changing the order of nonzero evaluations.
No increase in cache capacity, no new allocations, no cave noise or world data change.

Java 21 synthetic full legacy cave mask+strength benchmark, 737280 samples per run,
six alternating-order repetitions after three warms for each pattern, median:
| Workload | Test 25 (ms) | Test 26 (ms) |
|---|---:|---:|
| Vertical scan | 32.8925 | 26.3965 |
| Interleaved horizontal scan | 66.455 | 61.698 |

This is not FPS or end-to-end chunk throughput. Both aggregate strength checksums
were identical. Three regression tests compare masks and raw strengths against
Test 25 for 667400 coordinates, with additional unsupported-warp, nonfinite,
boundary, interleaving, region-switch and concurrent-worker tests. Test 25 bounds,
vertical pruning and Test 24 upload pacing are retained.
