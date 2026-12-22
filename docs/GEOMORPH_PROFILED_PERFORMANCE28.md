# Test 28 — production-path and measurement pass

Base: 38d590f6121f969b7fff82926e6dd66018fe19fc. Preserve all terrain assets,
both presets, 120 registered landforms, elevations, caves, biome ownership,
spawn and seasonal compatibility. No change to worldgen values or render limits.

- Extended cave inverse coordinate: truncate instead of floor only for the
  inverse of integer physical Y; the negative portion is integral and the
  fractional portion is positive. Preserve fractional coordinate for actual
  warped tunnel geometry.
- In both expanded Overworld cave paths, bypass the V2 region predicate for
  an empty component mask (the predicate returns false in that case).
- Timing-only profiler no longer incurs exact atomics for every cache visit.
  Studio worldgen diagnostics keeps exact counters by default; explicit
  JVM -Drealscale.density.cache_counters=true restores them with timing enabled.
  Set false to isolate timings. Normal games already had diagnostics disabled.
- Paired CI compares Test 27 and Test 28 on the same runner with matching
  seed, route, JVM options and JFR, reversing arm order across two runners.
  The ordinary six-server matrix retains sample timing and saves route JSON.
  Exact-counter-off matrix timings are not directly comparable to Test 27's
  exact-counter-on numbers. JFR sampling adds overhead to both arms equally
  by configuration, but actual overhead can vary.
- Rejected local experiments: last-column shortcut (vertical benefit but
  raster regression), entrance cache variants (regressions), and floor table
  (mixed outcomes). Do not ship these speculative changes.

No claim of whole-game speedup until paired and client measurements exist.
