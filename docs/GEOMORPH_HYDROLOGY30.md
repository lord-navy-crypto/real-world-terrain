# Test 30 — versioned regional spill and flat routing V2
Base 55840a44ef5c1ff00a718629d511a5d56b17bd8b. Retains the V1 algorithm and all
previous worldgen resource IDs. Only the two public GeoMorph presets choose V2.

Each mapped 128-block raster cell uses a local minimax escape to its own
radius-3 window perimeter. The lowest maximum height along any 8-connected
escape path is the candidate spill elevation. A fill over 24 mapped blocks
is rejected, preserving larger/deeper basins. A direct ray at or below the
center level proves a zero-cost escape and skips the search. This bounded
conditioning is deliberately not a global Priority-Flood.

D8 edges then descend conditioned heights. A multi-source equal-height
BFS computes distance to a lower outlet up to eight edges; flat edges
decrease this distance, so the graph is acyclic. No outlet within the bound
means the cell remains terminal. Tie breaks use fixed coordinate offsets,
not queue insertion order. Eight edges of flat dependency and three of
conditioning are added to the plan halo; upstream accumulation remains
16 edges. Raw source raster tiles (96 x 16 x 16 doubles per engine, plus
thread-local recent tiles) are immutable and LRU-cached across overlapping
plans to compensate for the larger halo. Existing 8-plan LRU is preserved.

Cave/aquifer behavior and both sea levels are unchanged outside the channel
band. A filled routing node can raise a local channel surface, but this is
not full basin lake inundation or a sediment model. Sea-relative depth cap,
24-block fill limit, and 8-edge flat horizon are explicit design values, not
calibrated physical constants. Large plains, lakes and continental catchments
still need multiscale outlet coordination. V2 changes new world generation;
do not manually switch an established world's noise settings.

Methods: Barnes, Lehman & Mulla (2014), Priority-flood,
doi:10.1016/j.cageo.2013.04.024; Barnes et al. (2014), drainage direction
over flat surfaces, doi:10.1016/j.cageo.2013.01.009. Adaptations above are
finite local algorithms, not exact implementations of global methods.

Tests: local shallow spill/deep sink, flat outlet/reachability, signed seam
parity for direction/accumulation, acyclicity, cache reuse and eviction,
offshore preservation. Dedicated server checks use the Test 29 actual water
block audit for both presets and spawn modes.
