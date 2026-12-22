# Test 23 — conservative vertical pruning of giant caves

The Test 22 terrain algorithms, all existing profile data, settings, cave geometry,
surface guards, small cave noise, and extra gallery design are retained.

The existing giant cave network uses a 47-component horizontal mask. Test 23
intersects it with a precomputed 16-canonical-Y band mask of each region's
hall and passage support. Bounds are expanded by three canonical units:
the original noise warp is at most two units and the floor of fractional
canonical height differs by less than one. Passage bounds are exactly the
original evaluator's vertical broad-phase radius; hall bounds use its original
radius. This may include false positives, never intentional false negatives.
The existing cross-cell sentinel bypasses refinement. The masked evaluator
and all final density composition arithmetic stay unchanged. The extended
profile's original extra-gallery checks remain unchanged.

Each existing region snapshot owns 111 longs (~888 B raw array payload);
eight snapshots add at most ~7 KiB per worker, without unbounded allocation.
The expanded cave density path is now also included in opt-in stage profiling.

Java 21 local benchmark, 5 region-wide grids, 1,670,400 candidate evaluations
per repetition, 2 warmups and 5 measured repetitions:
- horizontal-only candidates: 985565; combined candidates: 473337 (-52.0%).
- median elapsed: 98.064 ms -> 63.528 ms (-35.2%).
- checksums match (53995.14640941). 783920 direct bitwise comparisons,
  including negative coordinates, fractional canonical heights, boundary
  cases and +/- maximum permitted warp. CI adds cache reuse checks.
- This isolated benchmark does not predict world generation speed or FPS.
  It uses deterministic synthetic warp, not Minecraft noise. An edge-heavy
  sparse benchmark had no pruning benefit; performance varies by geography.

Dedicated server CI uses the same six Test 22 scenarios. No worldgen JSON
change, no changes to thread counts, no bypass of fluid/structure/lighting.
