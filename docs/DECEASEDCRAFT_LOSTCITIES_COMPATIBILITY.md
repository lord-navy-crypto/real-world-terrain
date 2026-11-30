# RealScale × DeceasedCraft / Lost Cities Compatibility

## Target

- Minecraft 1.20.1
- Forge 47.4.28
- RealScale Forge branch: `feature/forge-1.20.1-port`
- Compatibility branch: `feature/deceasedcraft-lostcities-compat`
- Target pack: DeceasedCraft DH Edition, 1.20.1 Forge
- Scope: city placement, terrain anchoring, streets, roads, highways, bridges, foundations, and terrain preservation.

The compatibility layer must preserve RealScale's selected world preset and its full terrain density functions. It must not require disabling mountains, valleys, rivers, oceans, caves, or custom biomes.

## Confirmed source-level mismatch

### RealScale

The reviewed RealScale Forge 1.20.1 source includes world-generation settings with a vertical range extending from `min_y=-64` through a configured height of `2096` for the Natural Automate and Ultimate profiles. Other profiles can use different vertical extents, so the compatibility layer must query the active world rather than hard-code a single build range.

### Lost Cities

The reviewed Lost Cities 1.20 source uses:

- A profile-defined `GROUNDLEVEL` (commonly Y=71 in the default profile).
- A city floor spacing of 6 blocks.
- City ground calculation: `groundLevel + cityLevel * FLOORHEIGHT`.
- Height-based city levels capped at level 8.

Its terrain feature levels city chunks to the computed city ground. On a much taller RealScale terrain, the fixed profile datum can cause a high mountain to be cut down toward the default city floor.

This is a world-generation integration problem, not a Distant Horizons rendering problem.

## First implementation committed — pending build and runtime validation

The compatibility branch now contains an optional Mixin bridge:

1. `LostCitiesTerrainAnchor` reads Lost Cities' provider and cached `ChunkHeightmap` through reflection. RealScale therefore has no hard compile-time dependency on Lost Cities.
2. The bridge checks the current dimension and its registered dimension-type key using mapped Minecraft APIs; only the RealScale Overworld namespace is eligible. Other world generators are left untouched.
3. The Mixin targets the `BuildingInfo` constructor immediately after its `waterLevel` field is assigned. This is before the building floor-height checks.
4. The profile datum is shifted so `groundLevel + cityLevel * 6` equals the sampled RealScale terrain height.
5. Multi-chunk buildings use the mean height across their complete footprint, so all sections share one ground level.
6. Lost Cities' bridge generator also reads the profile datum directly. The bridge Mixin redirects bridge placement and edge connections to the local city ground, and extends support columns down to that same ground. Non-RealScale worlds retain their original profile datum.
7. If the optional API lookup fails or Lost Cities is absent, the bridge leaves the original behavior unchanged.

This is a source-level first fix, not a finished compatibility release. Unit tests cover the six-block datum calculation, but the Forge build and in-game behavior have not yet been verified.

## Remaining work

### 1. Build and binary compatibility

- Run the Forge 1.20.1 compatibility matrix.
- Verify the exact constructor and field injection point against the Lost Cities JAR bundled with the target DeceasedCraft DH Edition.
- Confirm that the optional Mixin config loads safely when Lost Cities is absent.

### 2. Terrain adaptation

- Test city chunks on plains, rolling hills, steep slopes, mountain shoulders, valleys, and coastal terrain.
- Measure the amount of cut/fill per column.
- Add bounded local grading and retaining/terrace transitions if needed, without flattening large-scale landforms.
- Verify shared chunk edges to prevent abrupt height seams.

### 3. Infrastructure

- Verify road continuity across chunk borders.
- Verify the new bridge-level redirect against the installed Lost Cities binary and confirm bridge supports meet the terrain.
- Adapt highway supports to local terrain.
- Keep tunnels and underground sections below the local surface.
- Preserve DeceasedCraft's city profile, district assets, loot configuration, and gameplay behavior.

### 4. Acceptance checks

- RealScale mountain and valley profiles remain recognizable through and around cities.
- No large unintended vertical cuts/fills caused by the fixed city datum.
- Buildings have supported foundations.
- Roads connect across chunk borders and terrain transitions.
- Bridges and highways have valid supports.
- Tunnels do not open unintentionally onto the surface.
- City density and custom district assets remain intact.
- No server chunk-generation exceptions or deadlocks.
- Distant Horizons LOD is checked separately after near-field chunk generation passes.

## Required test input

The exact Lost Cities JAR and the DeceasedCraft `config/lostcities` files are still required for final binary verification and profile-specific tuning. The public Lost Cities 1.20 source branch is a reference; the installed modpack JAR is authoritative for the final injection target.
