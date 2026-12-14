# Cubic-world dependency investigation (2026-12-14)

Decision: no new required Minecraft mod or library. Keep the deterministic
JDK 21 core as the oracle and enable optional components only after parity,
license, platform, dependency-version, and heap/latency tests.

| Candidate | Role and decision |
|---|---|
| Java 21 concurrent APIs / NIO / CRC32C | **Used now:** platform workers, bounded leases, completion notifications, atomic file move. No virtual-thread speedup assumed for CPU noise. |
| fastutil 8.5.12 (Apache-2.0) | **Optional research adapter implemented/tested.** A 64-bit dimension-local index fits the +/-30M block region, not arbitrary int coordinates. Primitive-map fallback is exact. A local NeoForge mapped dependency cache contains this version; reuse the pinned game classpath if confirmed, do not shade a second version. |
| Caffeine 3.x | Candidate for a byte-weighted cache of immutable generated data and height summaries; use bounded maximumWeight and stats. Never auto-evict unsaved edits, active tickets or in-flight dependencies. Not adopted yet. |
| RegionLib (MIT) | Strong candidate for packing 3D cube records into regions. Repository has EntryLocation3D and SaveSection3D; audit allocation, concurrent mutation, atomic recovery, version compatibility and file bounds before adoption. Current sidecar is plain files for correctness-first research. |
| zstd-jni | Candidate for dense payload compression after baseline measurements; JNI distribution and arm64/other native platforms, decompression allocation cap, format/version and license/security audit required. Uniform cubes already need only one encoded byte and do not require compression. |
| LZ4 Java | Candidate only via supported maintained distribution after security review. Original lz4-java repo is discontinued and documents a security-related coordinate redirect; do not add historical 1.8.1 blindly. |
| OpenJDK JMH | Candidate development-only benchmarking harness with warmup/forks for maps, codecs, scheduler hot paths. No runtime dependency. |
| OpenCubicChunks / CubicChunks3 | Architecture references. CubicChunks3 README targets NeoForge/MC 1.21.6 and warns not yet usable; older rewrites are not a ready 1.21.1 runtime dependency. No upstream code copied. |
| C2ME NeoForge | Has a 1.21.1 distribution and can be an independent column-world performance baseline. It changes chunk generation/IO/loading; do not stack its scheduler with our future cubic engine without proof. |
| Moonrise | Has 1.21.1 NeoForge builds, replaces the chunk system and explicitly conflicts with C2ME. Architectural reference/independent benchmark only; not a required dependency. |
| Sodium / Distant Horizons | Keep their existing renderer/LOD pipelines for native worlds. True cubes require explicit compatibility and protocol work; no new dependency or rendering engine in this phase. |

Optional fastutil check uses the local cached artifact against the synthetic
index. Pin its Maven coordinates `it.unimi.dsi:fastutil:8.5.12` and verify SHA-256
`b5543ee08d062d551cf0a5c9bc0fb70588b0382079029ba48941fa9c9be8a5d4`.
The NeoForge module and its dependency configuration stay unchanged.

## Primary references

- https://github.com/vigna/fastutil
- https://github.com/ben-manes/caffeine and https://github.com/ben-manes/caffeine/wiki/Eviction
- https://github.com/OpenCubicChunks/RegionLib (verified MIT repository metadata and implementation tree)
- https://github.com/luben/zstd-jni
- https://github.com/lz4/lz4-java
- https://github.com/openjdk/jmh
- https://github.com/OpenCubicChunks/CubicChunks3/blob/dev/README.md
- https://modrinth.com/mod/c2me-neoforge?version=1.21.1
- https://github.com/RelativityMC/C2ME-neoforge
- https://github.com/Mottle/Moonrise
- https://modrinth.com/project/moonrise-opt

Future deployment policy: pin versions, verify artifact checksums, test
separate compatibility lanes, preserve licensing notices when code is
actually adopted, and never auto-load a conflicting chunk-system mod.
