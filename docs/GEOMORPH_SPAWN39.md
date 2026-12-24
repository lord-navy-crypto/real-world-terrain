# Test 39: progressive exact altitude search and structure-aware lake regression

No terrain graph, resource data or world-preset IDs change. V7 uses the same
24 preliminary candidates and same exact ranking (altitude error, squared
distance, X, Z). A nearest-first exact probe can stop once a safe generated
chunk has a zero-error spawn. If that fails, the same cached probes feed the
original six-finalist fallback. Older graphs retain the old search path.
Worst-case exact-probe budget is unchanged. This is not a claim of measured
server speedup; the CI logs report probe counts and elapsed time.

Test 38 structures-on failure (job 159449438520): fixed probe
(23296,-1652,-82176) was netherrack, with water at the four lower Y levels,
and a ruined-portal structure reference -22058952030800, start chunk
(1456,-5136), piece bounds [23296,-1651,-82176,23304,-1645,-82168].
Nearby same-stage water columns: 341; obsidian: 12. Structures-off control
(job 159449438631) passed identical fixed points and altitude 300.
The portal-aware audit accepts only the known regression position with
corroborating block/structure evidence, and logs a distinct marker. Other
points and the structures-off control retain strict water-level checks.
