# Test 22 — exact world generation performance

Scope: maintain Test 21 generation identity, all 120 model IDs, climate policy,
cave composition, depth/height maps, transition parameters, UI, spawn, seasons,
and old fast paths. No worldgen data JSON changes.

1. Regional kernels evaluate only the terms their profile actually consumes.
   Skip marine fine detail that never contributed to bathymetry; skip warped
   channels for abyssal hills and unused sine/hypot operations elsewhere.
2. Regional cell plans precompute the active anchor list and mismatch factors.
   Keep all nonzero weights, source arithmetic and order; never truncate a
   low-weight neighbor. Empty cells return the original base.
3. For both local and regional noise, reuse four deterministic corner values
   keyed by full signed cell coordinates, seed and noise-domain marker.
   Cache 128 cells per worker (32 in Low Memory), roughly 7.1 KiB / 1.8 KiB of primitive data; no locks,
   no approximations, no unbounded allocation. Interpolation order remains
   distinct between old local and new regional fields.
4. Retain column tile, anchor, triangle, cellular site, cave/vertical-window
   and existing rendering/visibility optimizations unchanged.

Local Java 21 microbenchmark (five measured repetitions after three warmups,
same inputs and baseline Test 21 code; not Minecraft frame rate):
- Regional combined land/ocean, 2,097,152 calls per repetition: median
  868.836 ms before / 487.904 ms after (43.8% lower elapsed time).
- Local 100-kernel engine, 524,288 contextual height calls per repetition:
  349.007 ms before / 298.455 ms after (14.5% lower elapsed time).
- Synthetic coherent noise: median 61.007 ms / 27.686 ms; random noise
  72.462 ms / 76.262 ms (5.2% slower). This is a locality optimization,
  not a universal speedup for every access pattern.
- 441,920 bitwise comparisons in local tests; same 100-kernel engine
  aggregate checksum across the two actual classpaths. CI test adds
  192,000 comparisons across multiple workers using mixed seeds/domains and 80,000 compact-cache comparisons.
  The retained Test 21 reference code is test-only, not packaged.

CI executes the existing NeoForge build, regression tests, old data export,
two presets × two seeds plus two altitude spawn tests. Headless route timings
are environment-dependent. They do not establish client FPS or memory
benefits on the user's computer. No physical validation or recalibration of
new geomorphology is claimed from performance-preserving changes.
