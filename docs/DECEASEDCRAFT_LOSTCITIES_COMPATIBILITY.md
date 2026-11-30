# RealScale × DeceasedCraft / Lost Cities Compatibility

## Target

- Minecraft 1.20.1
- Forge 47.4.28
- RealScale Forge branch: `feature/forge-1.20.1-port`
- Compatibility work branch: `feature/deceasedcraft-lostcities-compat`
- Target pack: DeceasedCraft DH Edition, 1.20.1 Forge
- Scope: city placement, terrain anchoring, streets, roads, highways, bridges, foundations, and terrain preservation.

The compatibility layer must preserve RealScale's selected world preset and its full terrain density functions. It must not require disabling mountains, valleys, rivers, oceans, caves, or custom biomes.

## Confirmed source-level mismatch

### RealScale

The uploaded `RealScale-Forge-1.20.1-47.4.28.jar` contains these relevant world-generation settings:

- `natural_automate_v2`: `min_y=-64`, `height=2096`, `sea_level=63`
- `ultimate`: `min_y=-64`, `height=2096`, `sea_level=63`
- Other presets use different vertical extents, so compatibility must query the active generator/world rather than hard-code one height range.

### Lost Cities / DeceasedCraft profile

The inspected DeceasedCraft city profile uses a conventional fixed city datum:

- `GROUNDLEVEL=71`
- city level thresholds: 75, 83, 91, 99 (higher defaults continue in Lost Cities)
- floor height: 6 blocks
- city ground calculation: `groundLevel + cityLevel * FLOORHEIGHT`

Lost Cities computes normal city level from fixed absolute height thresholds and caps the result at city level 8. This is not sufficient for RealScale's much taller terrain range.

### Terrain-destruction path

In Lost Cities 1.20 source, `LostCityTerrainFeature.doCityChunk` performs city-surface leveling. For every x/z column it calls `moveDown` from the top of the build range to the city ground, and may call `moveUp` when the column is lower. With the fixed city datum, a high RealScale mountain can be cut down toward the conventional city floor, while low terrain can be raised.

This is the primary compatibility defect to solve. It is not a Distant Horizons rendering problem.

## Proposed integration

Build an optional RealScale ↔ Lost Cities compatibility layer. It should activate only when both mods are loaded and the active Overworld generator is a RealScale generator.

1. **Dynamic city datum**
   - Sample the active RealScale generator's surface for the city chunk.
   - Derive a per-chunk Lost Cities baseline so the computed city ground is anchored to the sampled local terrain, rather than the fixed Y=71 datum.
   - Apply the anchor before Lost Cities calculates building floors, cellars, street parts, highways, and related vertical positions.

2. **Bounded terrain adaptation**
   - Replace unrestricted cut/fill with a bounded correction envelope.
   - Preserve large-scale RealScale landforms.
   - Allow modest local grading for building pads and road sections.
   - Use consistent shared-edge samples so adjacent city chunks do not create arbitrary seams.
   - Leave steep slopes as terraces / retaining transitions rather than flattening entire mountain systems.

3. **Infrastructure**
   - Verify road continuity across chunk borders.
   - Adapt bridges and highway supports to local terrain.
   - Keep tunnels and underground sections below the local surface.
   - Preserve the existing DeceasedCraft city profile, district assets, loot configuration, and gameplay behavior.

4. **Compatibility boundaries**
   - Do not copy DeceasedCraft city-generation code or its custom structures.
   - Integrate with the installed Lost Cities runtime and its public events/API where possible; use a narrowly scoped optional mixin only where the existing API cannot intercept the terrain-leveling stage.
   - Do not alter the NeoForge 1.21.1 branch.
   - Do not rewrite RealScale density functions or world presets to fit the city system.

## Test plan

Use new worlds and fixed seeds for each run:

1. RealScale alone — baseline terrain height samples and screenshots.
2. DeceasedCraft alone — baseline city layout and infrastructure.
3. RealScale + unmodified Lost Cities — reproduce and quantify the mismatch.
4. RealScale + compatibility layer — verify the fix.

Acceptance checks:

- RealScale mountain/valley height profile remains recognizable through and around cities.
- No large, unintended vertical cuts/fills caused by the old fixed city datum.
- Buildings have supported foundations.
- Roads connect across chunk borders and terrain transitions.
- Bridges/highways have valid supports.
- Tunnels do not open unintentionally onto the surface.
- City density and custom district assets remain intact.
- No server chunk-generation exceptions or deadlocks.
- Distant Horizons LOD is checked separately after near-field chunk generation passes.

## Required exact dependency input

Before writing the first mixin or binary compatibility shim, record the exact Lost Cities JAR version used by the target DeceasedCraft DH Edition and inspect its profile/config files. The 1.20 source branch is a useful reference, but the actual installed JAR is the authoritative target for method signatures and injection points.
