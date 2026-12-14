# Selective native chunk generation: exact Extended sky-cell experiment

Minecraft 1.21.1/NeoForge's native ChunkStatus pipeline operates on entire
16x16 columns. A FULL chunk can be accessed by block queries, entities,
lighting, structure placement, neighboring features, redstone, explosions,
packets and saves at arbitrary Y. Publishing partially generated columns or
treating ungenerated sections as air/stone is not safe for vanilla or modded
worlds; later generation could overwrite player builds or yield seed/order-
dependent caves and ores. True cubic streaming would require a replacement
chunk/storage/network/lighting architecture, not a small RealScale adapter.

The two preset heights are 2096 and 4064. Extended uses min Y -2032, sea
Y -1905 and max Y 2031: only 127 blocks lie below sea, and lowland surface
generally lies nearby. Its extra altitude is principally above lowlands;
mountain interiors can still contain extensive cave-bearing rock. Never
infer underground from absolute Y or suppress buried material by camera range.

## Exact selective material evaluation

Extended's earlier preliminary-height binary search and per-block open-sky
aquifer fast path are retained. The new experimental path captures the
actual final-density CacheAllInCell created by the native NoiseChunk
constructor, including Beardifier structure terrain effects. After vanilla
fills that cache, it tests a whole cell (typically 16x16x4):

1. Only exact Extended bounds, preliminary density contract and fixed fluid
   picker qualify. Check every aquifer X/Z grid intersected by the cell.
2. Every possible Y in the cell must be in the already-proven sky aquifer
   domain, strictly above the conservative local preliminary surfaces and
   sea, with all packed center coordinates in bounds.
3. All cached final densities must be finite and <=0. Any positive or
   nonfinite sample refuses the entire optimization.
4. The material path returns the same native AIR state and clears the fluid
   update flag. Original interpolation, density evaluation, chunk completion,
   biome generation, lighting, structure/feature placement and storage stay
   intact. Nonempty, uncertain, near-ground and underwater cells are ordinary.

No placeholder sections and no player-position dependent geology. This
avoids redundant per-block material/aquifer work in proven-empty cells;
it does NOT bypass final-density computation or the per-position outer
noise loop, and it does not postpone cave or ore generation. It is not a
Cubic Chunks implementation or a guarantee of faster FULL-chunk throughput.

## Guards and testing

Enable on the **worldgen server JVM** (integrated client JVM for singleplayer)
with `-Drealscale.extended.skyCellFastPath=true`. Default OFF; the new mixins
are not applied otherwise. `-Drealscale.extended.referenceNoise=true` always
wins and disables this experiment and earlier sky shortcuts. Natural Automate,
other dimension types, ordinary Nether/End and unrecognized fluid pickers
retain existing generation. Other worldgen mixin stacks are not certified.

Local pure Java tests compare 113,792 vertical fluid-band cases against
every constituent block, check negative X/Z grid ranges, reject nonfinite
or positive density and length mismatch. Mapped compilation is not runtime
Mixin/NeoForge validation.

The Extended Anvil workflow now runs seed 42 with and without the new
cell path, includes a seed-2 baseline, requires the opt-in one-time
classification marker, and compares the saved target chunk's raw block,
biome and heightmap encoding digest. Raw encoding mismatch may require
semantic investigation; no release if unexplained. The reference and
optimized runs must use new worlds, same seed and settings. Track generation
latency/GC and repeat many chunks across peaks, caves and modded structures.
No measured performance improvement until real server results.

## Operational scheduling

The existing vanilla ticket system prioritizes chunks that players and
simulation need. Use moderate server view distance (start at 6–8), simulation
distance (start at 4–5) and avoid concurrent unbounded pregeneration requests.
Distant Horizons' visual LOD does not require RealScale to implement a
second renderer; full chunk requests from DH/Chunky still cost server work.
Keep pregeneration bounded and separate from ordinary exploration. Never
drop required structure neighbor dependencies or mark ungenerated areas FULL.
