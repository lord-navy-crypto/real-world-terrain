# Cubic research — first in-game shadow test gate

Status: offline parity passed; game-runtime shadow probe not implemented.
This is a proposed engineering test specification, not a supported world preset.
Use Minecraft 1.21.1 / NeoForge 21.1.249 / Java 21, on a disposable save only.
Do not merge the research branch into the packaged Extended Terrain candidate.

## Stage A: passive runtime capture

At server-thread-owned worldgen callbacks, capture immutable primitive samples
and metadata from the actual seed-resolved density router. Read only existing
generation work; do not ask ServerChunkCache for more chunks, do not mutate
chunk status, do not read live mutable registries on worker threads, and do
not replace the Anvil format. Capture dimension, seed/config/registry identity,
XYZ, raw density, interpolation stage, native preliminary height, aquifer result
and surface height. Record structure/Beardifier contributions separately.
Bound the probe queue by record count and estimated bytes; on overload skip
diagnostics with explicit dropped-record counts, never block native generation.

Begin with a few preselected 16-cube windows in both Extended and Natural
Automate. Include negative/positive coordinate seam, bedrock margin, sea
level, highland caves above sea level, peak, underwater caves and structures.
Require valid native sample coverage rather than treating missing as air.
Use an explicit enable flag and a unique disposable output path.

## Stage B: deterministic replay

Replay captured fields in an isolated adapter against the native density samples.
Separate raw density from interpolated density and density signs from
block-state results. Verify exact double parity where operation order is
identical; if interpolation differs, document numeric tolerance and check all
sign changes close to zero. Report sample counts, coverage, mismatches and
coordinates, wall times, p50/p95/p99 worker times, queue size and drop counts.
No acceptable silent mismatch. Do not claim fluid, biome, or block parity from
density-only comparison.

## Stage C: native compatibility proof

Extend the probe to native block/biome/heightmap digests, structures, carvers,
fluid boundaries and cross-cube feature writes. Same seed, mod list, datapacks
and settings; test adjacent windows, movement, portal/teleport, world reopen,
and mods that inject biomes, ores, cave features or structures. Record
server tick latency, JVM heap/GC and CPU per test, with baseline and probe-only
controls. A separate test must validate the probe itself has bounded overhead.

Only after these gates pass should a separate test-only mod explore replacing
native chunk storage, lighting, network and ticket semantics. The first probe
is diagnostic and must leave the Minecraft save and gameplay unchanged.
