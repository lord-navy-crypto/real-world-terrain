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

The uploaded target binary is `lostcities-1.20-7.4.11.jar` (manifest implementation version `1.20-7.4.11`). Its bytecode confirms the following:

- A profile-defined `GROUNDLEVEL` (commonly Y=71 in the default profile).
- A city floor spacing of 6 blocks.
- City ground calculation: `groundLevel + cityLevel * FLOORHEIGHT`.
- Height-based city levels capped at level 8.
- `BuildingInfo.getCityGroundLevel()` returns `groundLevel + cityLevel * 6`.
- `IDimensionInfo.getHeightmap(ChunkCoord)` returns a `ChunkHeightmap` whose `getHeight()` is derived from the active chunk generator's base-height query.
- The private static `Bridges.generateBridge(LostCityTerrainFeature, BuildingInfo, BuildingPart, Orientation)` contains five direct `LostCityProfile.GROUNDLEVEL` reads and one `BuildingInfo.groundLevel` read.

Its terrain feature levels city chunks to the computed city ground. On a much taller RealScale terrain, the fixed profile datum can cause a high mountain to be cut down toward the default city floor.

This is a world-generation integration problem, not a Distant Horizons rendering problem.

## Exact target JAR verified; implementation build/runtime validation pending

The compatibility branch now contains an optional Mixin bridge:

1. `LostCitiesTerrainAnchor` reads Lost Cities' provider and cached `ChunkHeightmap` through reflection. RealScale therefore has no hard compile-time dependency on Lost Cities.
2. The bridge checks the current dimension and its registered dimension-type key using mapped Minecraft APIs; only the RealScale Overworld namespace is eligible. Other world generators are left untouched.
3. The Mixin targets the `BuildingInfo` constructor immediately after its `waterLevel` field is assigned. This is before the building floor-height checks.
4. The profile datum is shifted so `groundLevel + cityLevel * 6` equals the sampled RealScale terrain height.
5. Multi-chunk buildings use the mean height across their complete footprint, so all sections share one ground level.
6. For the verified 7.4.11 binary, the bridge Mixin redirects all five direct profile-ground reads and the single BuildingInfo-ground read. Bridge deck placement and support endpoints therefore use the same `groundLevel + cityLevel * 6` datum on RealScale, while non-RealScale worlds retain their original values.
7. If the optional API lookup fails or Lost Cities is absent, the bridge leaves the original behavior unchanged.

The constructor injection point and bridge read counts are now verified against the exact uploaded 7.4.11 JAR. Unit tests cover the six-block datum calculation. The current branch is still a draft implementation: the Forge compatibility matrix must pass, and the newly built compatibility JAR must be tested in-game before release.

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

## Uploaded runtime evidence and remaining input

The uploaded `latest(9).log` confirms that RealScale 2.0.0-forge.1.20.1 and Lost Cities 1.20-7.4.11 both load in the DeceasedCraft client. It records Forge 47.4.0 (the target build is 47.4.28). No RealScale or Lost Cities world-generation exception appears in the relevant startup/session log sections; the visible model and Oculus shader errors are unrelated to this terrain bridge.

The uploaded RealScale JAR is the existing 2.0.0 baseline: its manifest has no `MixinConfigs` entry and it contains no `realscale.lostcities.mixins.json`. It therefore does not contain this compatibility implementation and cannot be used to runtime-test the new bridge.

The log also shows a separate `lostcities:lostcity` dimension alongside `minecraft:overworld`. The current bridge intentionally activates only when Lost Cities is generating on a RealScale Overworld. If the required target is instead to replace the separate `lostcities:lostcity` dimension's terrain generator with RealScale, that is a different integration architecture and must be decided before implementing it.

Still needed for profile-specific tuning: the DeceasedCraft `config/lostcities` directory (especially the selected profile and any custom world-style assets).
