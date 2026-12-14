# RealScale Cubic World — Phase 3 offline engineering prototype

This is a separate Java 21 research source tree, NOT a Minecraft mod or
a playable preset. It is not referenced by the NeoForge build and does not
touch the public presets, Minecraft saves, networking, lighting, renderers,
or existing terrain generators. The ordinary core uses synthetic terrain.
The separate Phase 3 bridge compiles selected, unmodified RealScale production
math classes with synthetic input fields; its output is density signs only,
not the native Minecraft block/biome/feature output.

## Run

```sh
bash research/cubic-world/check.sh
bash research/cubic-world/check.sh --bench
bash research/cubic-world/check-production-density.sh
FASTUTIL_JAR=/path/to/fastutil-8.5.12.jar bash research/cubic-world/check-fastutil.sh
```

The ordinary test requires only JDK 21. Optional primitive-index parity
uses a verified Minecraft-compatible fastutil 8.5.12 JAR, not a new
NeoForge dependency. Temporary output is cleaned automatically.

## Implemented modules

| Module | Purpose |
|---|---|
| CubeKey / CubeBounds | Full signed block-coordinate round trips; finite section-aligned dimension; six face neighbors |
| PackedCubeIndex | Checked 64-bit dimension-local packed index; full-coordinate fallback required outside 22-bit X/Z, 20-bit Y |
| CubeTicket / CubeInterestTracker | XYZ demand window; rebuild only when the player's cube or configuration changes |
| CubeTask | Explicit strict earlier-stage dependency DAG |
| CubeScheduler | Coalesced owner tickets, bounded admission and per-owner graph reuse, reverse dependency index, dual ordered ready queues, optional bounded retention, cancellation and retries |
| CubeExecutor | Fixed platform-worker pool, bounded leases, completion-event wakeups |
| CubeData | Immutable 4096-byte-or-uniform-one-byte synthetic block payload; canonical SHA-256 |
| CubeBackend / SyntheticCubeBackend | Side-effect-free backend contract; exact synthetic air fast path and immutable cross-cube surface read |
| CubePersistence / CubeStore | Separate per-cube sidecar, world identity, format version, CRC32C, revision CAS, atomic rename, no native world access |
| CubeReadyLoader | Read-through for persisted final payloads; bounded per-key-generation coalescing with 64 stripes |
| FastutilCubeIndex (optional) | Primitive long map and object fallback; isolated parity test |

## Scheduler semantics

Tickets request a rectangular 3D window clipped to finite world bounds.
Each stage needs explicitly listed previous-stage inputs. For this
fixture FEATURES needs self plus up to six TERRAIN faces; LIGHT needs
self plus up to six FEATURES faces; READY needs self LIGHT. Real Minecraft
features/light have different, often larger, dependencies. LIGHT forwards
data only; READY means synthetic data completed, not Minecraft FULL.

Overlapping tickets merge by task. Admission uses a full candidate dependency
union and commits only if all limits hold. This conservative design rejects
an oversized request rather than silently dropping dependencies. A fair
dispatch every eighth task (configurable) prefers the oldest eligible task;
the rest use priority class, weighted Manhattan XYZ distance and stable
coordinate tie-break. Parallelism is bounded, tasks never wait on one another
inside workers, and callbacks with wrong lease IDs are rejected. Removed
in-flight tasks are not interrupted; they hold their lease until completion.
If their demand or required dependency data disappeared, the output is
discarded; later re-request may regenerate it. Failed tasks require explicit
retry. The default scheduler drops finished data when no longer demanded.
An optional CacheLimits(entries, bytes) enables retention of pristine immutable
stage outputs after unloading. It removes oldest retained entries when either
limit is reached. Cost is estimated as 128 bytes plus encoded payload size
per entry, not actual JVM heap consumption. Stage outputs are promoted only
after all dependencies are complete; absent or evicted entries regenerate.
The scheduler and its cache must be scoped to one immutable world/gen identity
(seed, generator version, configuration and datapacks). No player edits,
persisted final data, live registries or nondeterministic outputs may enter
this retention path. Cache is default-off and in-memory only.

Identical tickets short-circuit. Unchanged owners reuse their dependency
plans, retaining at most four times maxTasks total plan entries. A changed
owner with overlapping windows and the same dimension/stage updates its plan
using at most six disjoint entering/leaving rectangular slabs each. Reference
counts track live roots and incoming DAG edges; zero references remove the
vertex and release its dependency edges. Priority-only changes touch no roots.
Stage/dimension/disjoint changes rebuild the owner plan. The candidate maps
are copied before modification so rejected admissions preserve the previous
state. The union, priorities and reverse dependencies are still rebuilt
transactionally at interest changes. The ready queues are indexed by priority
and age; completion checks only direct successors, not all desired entries.
Queue insertion/removal is logarithmic in eligible tasks; a ticket reconcile
still visits the union. The regular limits constrain active tasks/leases,
not exact object overhead; retention is a separate budget. Running leases
retain immutable input references. Only a single coordinator should pump
the executor and own its leases.

## Persistence semantics

The sidecar is separate from Anvil. Before writing, bind it to one UUID,
world seed and generator revision. Refuse directories marked as native
Minecraft worlds. Files carry dimension and XYZ key, format version, record
revision, encoded payload and CRC32C. Uniform cubes record one value,
dense cubes 4096 values. Missing is not air: only actual missing files are
treated as absent, while corruption and IO failures propagate.

A single cooperative writer locks the root. Atomic move is required, and
file data are forced to disk before replacing the target. Directory fsync
is best effort; power-loss durability, transactions across multiple cubes,
untrusted filesystem paths, cross-process adversarial races and large-scale
region packing are unverified. No claim of production-safe Minecraft saves.

`writeGenerated` never overwrites edited records; an unexpected generation
digest mismatch is refused. `writeEdit` uses the expected revision and a
monotonically increasing revision. The optional final-payload read-through
loader avoids generation on disk hits and coalesces same-key misses. This
is an isolated read path; the stage scheduler remains separate. Edited final
payloads must never be treated as pristine earlier-stage dependencies.

## Validation and initial local measurements

All checks in `CubeResearchChecks` ran successfully on Java 21:

- 100,000 random signed block-coordinate round trips, 100,000 packed-coordinate
  round trips, min/max boundaries and negative coordinates.
- Hard capacity, near-player preference, fairness, shared multi-player
  requests, cancellation/re-attachment, stale completions, explicit failure
  and retry, dimension changes and same-cube movement.
- 51 requested READY digests identical across reversed ticket order and four
  worker execution versus shuffled serial execution; seed change changes result.
- 762 synthetic terrain cubes in three full 254-cube columns: 727 proven
  uniform-air cubes returned without per-block density calculation; exact
  hashes match reference every time. 143,360 versus 3,121,152 enumerated block
  positions (95.4% fewer in this particular synthetic lowland fixture).
- Twelve simultaneous final-payload loads generated once; persisted edited
  records avoided generating entirely. Reopen, corruption, revisions and
  native-world guard tested.
- Optional fastutil map lookup/removal parity on 100,000 keys; full-coordinate
  fallback and dimension separation tested.

An illustrative **single local run** after adding completion wakeups processed
125 READY requests (1010 total DAG tasks) in 311 ms with one worker and 177 ms
with four. Timings vary with machine/JIT/order and include coordinator overhead;
not a reliable throughput ratio or a Minecraft benchmark. Do not extrapolate
from synthetic terrain to FPS, RealScale generation, or third-party mod packs.

## Phase 2 local validation

The complete original JDK test suite still passes. New checks:

- 27 READY cubes, 306 dependency tasks: empty-cache revisit dispatches another
  306 jobs; adequately sized retention restores all 306 with zero new worker
  jobs, exact digest parity. Retained data are not visible as active cubes.
- 20 overlapping/two-owner movement and removal steps: large, tiny and disabled
  caches agree on all READY digests. The large cache records 1,367 hits including
  warm-up; the intentionally tiny 48-entry / 8192-byte cache records zero hits
  in this dense movement fixture and 1,424 evictions. A separate all-air
  partial-stage test with eight retained entries reuses exactly eight tasks and
  validates digest parity. This demonstrates real cache-size sensitivity.
- Unchanged ticket is a no-op; moving one owner rebuilds only its plan.
  Plan entries and retained bytes/entries remain within their budgets.
- With 1010 tasks, single-job dispatch and no interest changes, phase 1's
  algorithm would inspect 1,021,110 desired entries (1011 dispatch attempts
  including the final empty attempt). Phase 2 actually performs 3,935
  readiness checks, including initial admission and successor notifications.
  These counts compare traversal work, not total CPU instructions or elapsed
  time. Queue operations also incur overhead.
- Latest local timing: 47 ms (one worker), 58 ms (four workers), with 1010
  synthetic tasks after other tests warmed the JVM. This is not a reliable
  parallel speedup or cross-phase timing comparison.

## Phase 3 local validation

- Sliding movement: 180 independent full-DAG membership and reference-count
  comparisons (random movement, goal changes, resizes, clipped vertical and
  signed horizontal edges), plus failed-capacity rollback. Over 39 one-cube
  horizontal steps with 7x5x7 target windows, only 1,365 entering and 1,365
  leaving roots; 8,424 newly expanded vertices versus 69,030 for full
  reconstruction (87.8% fewer expansions, not wall-time speedup). Copying the
  owner map and rebuilding the union remain linear costs.
- Production bridge: compiles actual repository GeoMath, TerrainArchetypeMath,
  MountainReliefMath, ExtendedSkyMath, ExtendedVerticalMath, both Grand cave
  geometry kernels, domain composition, diagnostics and profile helpers. Uses
  current Natural Automate morphology coefficients, synthetic deterministic
  upstream climate/noise signals, and the production Extended Terrain density
  gradient. Only giant-cave and entrance geometry are connected; warp is zero,
  small caves omitted, and density signs are not actual block states.
- 24,000 exact-double masked-vs-direct cave density comparisons, 600 carved
  samples (593 above the production sea level). 30 cube SHA-256 comparisons
  at seam/negative/bottom/sky sites. No native NoiseChunk parity claim.
- One 254-cube vertical column: 107 solid, 3 mixed, 144 void; all 144 void cubes
  proven by monotonic base bound without enumerating their voxels. 450,560
  visited versus 1,040,384 positions; 253 horizontal morphology cache hits
  after one 16x16 column sample. Cache is per-worker, capped at 128 columns,
  configurable down to zero; each altitude array contains 256 doubles.
- Nine requested READY cubes produce the same digests with 1 and 4 workers;
  retention restores the stage outputs without new jobs. Nine vertical
  flight/teleport windows spanning sky and deep terrain: 81 READY digest
  comparisons, at most five vertical layers and 154 stage tasks per active
  window, 308 retained stage hits. Halo is the offline DAG only, not native
  feature/light requirements.

## First in-game test gate (not yet implemented)

See the [shadow-test plan](../../docs/research/CUBIC_SHADOW_TEST_GATE.md).
The next safe runtime experiment is instrumentation of a disposable test
world, comparing game-resolved density and block samples without replacing
native chunks, writing experimental saves, or enabling a playable preset.

## Next engineering gates

1. Remaining scheduler work: incremental union/priority updates, cache
   admission based on revisit likelihood, byte accounting for live inputs
   and realistic profiling. Current queues and retention are research-only.
2. Map actual 1.21.1 NoiseChunk/NoiseRouter, biome/heightmap and structure
   state to immutable cube snapshots, inventory interpolation and Beardifier
   dependencies. Compare seeded native raw density, interpolated density,
   full-column block/biome/heightmap digests, negative-Y chunks, cave exits,
   water and structures.
3. Design owned feature writes and fluid/light border convergence. Measure
   halo radius required by each vanilla or modded feature; reject unsupported
   work, do not substitute fake air. Retain full-column fallback where required.
4. Analyze region-based packing/transaction recovery and actual compatibility
   facade. No native-world writeback until separate review.
5. Only then design game runtime tickets, packet protocol and renderer
   compatibility; no existing mod, preset or public release is modified here.
