# Native tall-world section rendering (client experiment)

Natural Automate has 131 vertical sections (Y -64..2031); Extended Terrain
has 254 (Y -2032..2031). Both continue to use Minecraft's 16³ RenderSection
grid, SectionOcclusionGraph, frustum, face culling, and native mesh upload
queue. There is no RealScale renderer, extra raycast per section, camera-Y
window, distance override, or worldgen change. Hidden solid sections, empty
air, and visible caves are handled by the renderer as before.

## Identified overhead

In the pinned Minecraft 1.21.1 mapped client, ViewArea.createSections creates
every section in the horizontal view grid at every Y. RenderSection eagerly
creates one VertexBuffer per native layer; VertexBuffer immediately generates
two OpenGL buffer names and one vertex-array name, before any mesh upload.
At an illustrative horizontal render distance of 8 chunks, there are 289
columns, 37,859 section slots for Natural Automate and 73,406 for Extended.
For five native layers, this means 567,885 and 1,101,090 GL names respectively
at view-area initialization. These are potential GL names, not bytes of VRAM
or evidence of an FPS improvement. The Java section and layer objects remain.

The experiment keeps the native VertexBuffer objects valid and defers only
their GL-name allocation until first native bind. Vanilla's mesh and index
upload tasks both bind before upload, on the render thread. Empty/unvisited
layers need no names; closing never-bound objects marks all three names -1,
as vanilla does, without calling GL deletion. Existing bound resources
continue to follow vanilla lifetimes. Reused sections may accumulate allocated
layers over time; this is not a new eviction or GPU-memory management system.

## Opt-in and compatibility

Add to the *client JVM arguments*:
`-Drealscale.client.native_section_buffers=true`

Default is OFF. Startup log: `REALSCALE_NATIVE_SECTION_BUFFERS enabled=true`
if the mixin configuration is applicable. Only the exact two RealScale
dimension-type IDs and matching bounds defer allocation. Dedicated servers,
ordinary dimensions, and known replacement/shader/LOD renderers are excluded
from the experiment (Sodium, Embeddium, Rubidium, Iris, Oculus, OptiFine,
VulkanMod, Canvas, Nvidium, Distant Horizons). Such renderers use their own
native visibility and allocation pipelines; there is no extra dependency.
Unknown renderer stacks are not certified. Existing optional DH API adapter
and visibility telemetry are independent; no cave LOD culling is newly enabled.

## Verification and release gate

- Scope regression covers exact presets, wrong heights/namespace, nesting,
  exception cleanup and thread isolation; Java sources compile against the
  mapped NeoForge 21.1.249 / Minecraft 1.21.1 classes.
- On a real client, confirm both mixins apply and load each preset with flag
  off/on. Use identical pregenerated worlds, camera trajectories, render
  distance, resource packs, JVM and hardware; repeat at distances 8 and 16.
- Check tall peaks, looking down from a mountain, caves at positive/negative
  Y, vertical shafts, open canyons, glass and water, mining, teleportation,
  resource reloads, render-distance changes, dimension transitions and quit.
  Require no visual regression, no GL errors, no missing chunks or layers.
- Measure initial ViewArea initialization latency, GL-name counts, heap/VRAM,
  p50/p95/p99 frame times, upload queue and sustained flight. Compare against
  unmodified vanilla; test Sodium/DH stacks separately with experiment disabled.
- Do not enable by default or claim measured gains before that real-client run.
  This client optimization does not solve server worldgen, network or storage
  cost of tall worlds.
