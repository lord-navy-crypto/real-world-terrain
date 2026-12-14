# RealScale Cubic World Architecture — research-only branch

Status: Phase 3 isolated offline prototype, not a playable preset or a release candidate.
Target baseline: Minecraft 1.21.1 / NeoForge 21.1.249 / Java 21.
Source baseline: 905481f1d2a4416b8cfd3b012fea47bb8159fb99 (the Extended Terrain personal-test candidate).
Branch: research/cubic-chunks-architecture.

No new world presets, mixins, registries, runtime dependencies, native storage formats or
Minecraft worldgen code are enabled by this branch. The standalone prototype uses an independent
synthetic backend and disposable research sidecar. See [prototype README](../../research/cubic-world/README.md)
and [dependency decisions](CUBIC_DEPENDENCIES.md). The branch is deliberately separate
from the public mode selector and the Extended Terrain personal-test build.
Do not merge it into main or the Extended Terrain feature branch without a
separate design decision and runtime compatibility gate.

## Motivation and scope

Both Natural Automate (2096 blocks) and Extended Terrain (4064 blocks)
currently use native column-based generation. Minecraft already organizes
block data into 16-cubed sections, but native ChunkPos addresses X/Z and
ChunkStatus completes an entire column. A true cube architecture requires
independent 3D lifecycle, scheduling and persistence, not just a rendering
window or omission of expensive material work in air.

The first research target is finite 4064-height cubes, NOT infinite Y.
Preserve Extended Terrain's exact geology, sea-relative altitude, cave
domains and deterministic seed behavior. Near lowland surface its sea level
is -1905; high mountains still contain deep cave-bearing rock. Cubes must
not replace caves with filler or generate different geology depending on
which player explored first.

## Architectural alternatives to assess

A. Existing native columns, internally partitioned calculation/cache tasks:
lowest compatibility risk; cannot publish individual cubes as fully loaded
without the entire native column contract.

B. Sidecar cube generation/storage with a compatibility column facade:
potentially improves generation locality. Must define exactly how native
queries of nonresident cubes complete, are scheduled or refuse unsafe access;
a facade returning fake air/stone is forbidden.

C. True cubic world engine:
independent 3D tickets, statuses, storage, light, entities, networking,
features and client-side section lifetime. Largest reward and highest
compatibility burden; not currently authorized for implementation.

Investigate A and B first as evidence gathering, and evaluate C independently.
Do not silently migrate existing worlds.

## Candidate contracts (design only)

- CubeKey = (dimension, signed cubeX, cubeY, cubeZ), explicit signed coordinate
  arithmetic, floorDiv/floorMod for negative coordinates. A 16 x 16 x 16
  block cube is the initial research unit. Keep local block coordinates and
  global physical/sea-relative Y explicit.
- Define deterministic generation dependencies as a DAG: metadata,
  density/terrain, caves/fluids, biome features/structures, lighting,
  persistence and publication. These are proposed stages, not native statuses.
- Generation output must be independent of exploration order, camera Y and
  thread scheduling. Cross-cube ores, carvers and feature writes need ownership,
  deterministic seeds and ordered/idempotent dependency processing.
- Never expose partially generated terrain as full, overwrite real player
  edits, or substitute unknown blocks with air. Save state distinguishes
  absent, generated, modified and durable.
- Use bounded 3D tickets, prioritize visible/player-near cubes, reserve
  throughput for dependencies, support cancellation and starvation prevention.
  Multiple players/portals/teleports must share work and release tickets.
- Preserve conservative vertical sunlight and fluid connectivity. Native
  heightmaps, biome queries, structure location and spawn selection require
  explicit column summaries and verified behavior across cube boundaries.
- Client/network design must keep actual loaded cubes and mesh state coherent;
  prefer vanilla/Sodium native culling wherever the API permits. No new
  renderer or protocol until the server data contract is validated.
- Third-party worldgen registry definitions are preserved. Unsupported
  direct ChunkAccess assumptions are logged/rejected, not falsely certified.

## Research milestones (offline research authorized; runtime integration requires review)

0. Inventory pinned mapped classes: ChunkAccess, ProtoChunk, LevelChunk,
   LevelChunkSection, ChunkStatus, ChunkMap, DistanceManager, ServerChunkCache,
   NoiseChunk, NoiseBasedChunkGenerator, ChunkSerializer/RegionFileStorage,
   level light engine, heightmaps, section-based client rendering and packet
   format. Map each access path and its assumptions about complete columns.
1. **Offline prototype implemented:** coordinates, packed index, 3D demand tickets,
   DAG, bounded workers, synthetic backend, sidecar and read-through loading.
   Local regression checks and optional primitive index parity passed. No runtime Minecraft integration.
2. Consider an offline generation adapter against the exact noise/cave graphs.
   Capture block/biome/fluid digests from native reference worlds and compare
   identical cube content generated in different orders, including neighbors.
3. Design crash-safe experimental persistence and player-edit safeguards.
   Disposable new worlds only; no conversion/import.
4. Design native API compatibility and light/network proofs before allowing
   a playable opt-in runtime. Separate review required for any runtime code.
5. Benchmark same seed/camera path, p50/p95/p99 generation latency, throughput,
   heap, GC, MSPT, saved bytes, chunk/cube residency, client frame timings.
   Require zero seams, missing structures, changed ores in equivalent worlds
   unless separately intentional, and lost edits.

## Upstream reference study

- https://github.com/OpenCubicChunks/CubicChunks — earlier public cubic-chunk
  implementation; version-specific design reference, not a 1.21.1 dependency.
- https://github.com/OpenCubicChunks/CubicChunks2 — archived MC 1.18 rewrite.
- https://github.com/OpenCubicChunks/CubicChunks3/blob/dev/README.md — upstream
  documents a NeoForge/MC 1.21.6 rewrite and currently warns it is not usable.
  Inspect its architecture as reference only; do not copy code without license
  review or assume compatibility with the pinned 1.21.1 baseline.

## Release isolation

The parent commit remains the package candidate. The initial research commit contained documentation only. Subsequent Phase 1 commits add isolated research sources outside NeoForge. The personal-test artifact must be built from
feature/extended-terrain-4064 and retain exactly Natural Automate and Extended
Terrain in the existing preset menus. No research branch merge or release.

### Phase 2 scheduler update

The standalone JDK research code now uses a reverse dependency index and
dual ordered ready queues instead of scanning and sorting the whole active
graph per dispatch. Owner plans are reused for unchanged tickets; the full
union is still rebuilt when interest changes. Optional memory retention
is bounded by entry count and estimated bytes and only accepts pristine
deterministic stage outputs under one immutable generator identity. It is
not a cache of edited Minecraft saves and not enabled in production.
The research README records exact visitation counts, digest parity, cache
budget stress and remaining limitations.

### Phase 3 research update

Per-owner DAGs now update overlapping XYZ windows by slab difference and
reference counts. The union still rebuilds conservatively on interest changes.
A separate JDK test compiles unmodified RealScale production math classes to
connect morphology, extended height, and giant cave kernels to the same
research scheduler. It is a density-only bridge with synthetic upstream
fields, zero warp and no small caves. Native Minecraft parity is not implied.
See the research README and CUBIC_SHADOW_TEST_GATE.md for the test boundary.
