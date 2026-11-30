# RealScale × DeceasedCraft / Lost Cities Compatibility

## Selected target

- Minecraft 1.20.1
- Forge 47.4.28 (compatibility matrix also checks Forge 47.1.0–47.4.0)
- RealScale Forge branch: `feature/forge-1.20.1-port`
- Compatibility branch: `feature/deceasedcraft-lostcities-compat`
- Target pack: DeceasedCraft DH Edition, Minecraft 1.20.1 Forge
- Chosen architecture: **RealScale terrain in `minecraft:overworld`, with Lost Cities structures generated in that same Overworld.**

The separate `lostcities:lostcity` dimension is not replaced, redirected, or reconfigured by this integration. It keeps its own generator, profile, save data, and gameplay.

The compatibility layer must preserve RealScale's selected world preset and its full terrain density functions. It must not require disabling mountains, valleys, rivers, oceans, caves, or custom biomes.

## Binary evidence from the supplied JARs

### RealScale

The uploaded RealScale baseline is `RealScale-Forge-1.20.1-47.4.28.jar`, version `2.0.0-forge.1.20.1`. Its world presets use `minecraft:overworld` as the dimension key and RealScale dimension-type keys such as `realscale:realism_max_overworld`, `realscale:ultimate_overworld`, and `realscale:continental_overworld`. The compatibility check therefore uses both the `minecraft:overworld` dimension key and the `realscale` dimension-type namespace.

### Lost Cities

The supplied target binary is `lostcities-1.20-7.4.11.jar` (manifest implementation version `1.20-7.4.11`). Its bytecode confirms:

- The Lost Cities biome modifier adds `lostcities:lostcities` to the `#minecraft:is_overworld` biome tag at `raw_generation`.
- The default dimension/profile map includes `lostcities:lostcity=biosphere` and `lostworlds:abyss=biosphere_caves`; it does not enable `minecraft:overworld` by default.
- `LostCityFeature.getDimensionInfo(WorldGenLevel)` checks the active dimension's profile mapping before constructing its dimension info. Without an Overworld profile, it returns no Lost Cities dimension info, so the biome feature does not generate cities there.
- City ground is calculated as `groundLevel + cityLevel * 6`.
- `BuildingInfo.getCityGroundLevel()` returns that same value.
- `IDimensionInfo.getHeightmap(ChunkCoord)` obtains terrain height from the active chunk generator.
- The private static `Bridges.generateBridge(LostCityTerrainFeature, BuildingInfo, BuildingPart, Orientation)` contains five direct `LostCityProfile.GROUNDLEVEL` reads and one `BuildingInfo.groundLevel` read.

The uploaded `latest(9).log` confirms that both RealScale and Lost Cities 7.4.11 load in the DeceasedCraft client. It also shows a distinct `lostcities:lostcity` dimension alongside `minecraft:overworld`. The original RealScale JAR has no `MixinConfigs` manifest entry and does not contain the compatibility mixin configuration.

## Implementation

### 1. Enable Lost Cities in the RealScale Overworld

`LostCityFeatureOverworldProfileMixin` brackets `LostCityFeature.getDimensionInfo` and redirects its single `Config.getProfileForDimension` lookup. The selected profile is supplied only to the active RealScale Overworld world-generation call; Lost Cities' global dimension/profile map is not modified.

The profile-resolution logic:

1. Runs only for a `WorldGenRegion` belonging to `minecraft:overworld` whose registered dimension-type key uses the `realscale` namespace. This avoids activating the profile during Lost Cities' early spawn-position query, which receives a `ServerLevel`.
2. `LostCitiesSpawnPointMixin` also skips Lost Cities' profile-based spawn search for the RealScale Overworld, leaving the initial spawn selection to Minecraft/RealScale.
3. Reads any profile already configured for `minecraft:overworld`. A valid explicit Overworld profile takes precedence and is not overwritten.
4. If the Overworld has no profile, reads the profile assigned to `lostcities:lostcity`. It inherits that profile only when its landscape type is the normal surface type (`LandscapeType.DEFAULT`).
5. Dimension-specific profiles for spheres, caverns, space, or floating islands fall back to Lost Cities' standard `default` surface-city profile. This prevents a profile designed for a separate world type from imposing its own fixed-height landscape on RealScale.
6. Returns the selected profile only for the current `LostCityFeature.getDimensionInfo` call. Other dimensions continue to use Lost Cities' original `Config.getProfileForDimension` result, avoiding global cache changes and cross-world leakage.

This enables Lost Cities' existing Overworld biome feature without changing the separate `lostcities:lostcity` dimension. Vanilla Overworlds and other non-RealScale dimensions continue to use Lost Cities' original profile lookup.

### 2. Anchor city ground to RealScale terrain

`LostCitiesTerrainAnchor` reads Lost Cities' provider, chunk coordinate, city level, and cached `ChunkHeightmap` through reflection. The constructor Mixin targets `BuildingInfo` immediately after its `waterLevel` field is assigned and before floor/cellar height checks.

The profile datum is shifted so:

```text
anchoredGroundLevel = sampledSurfaceY - cityLevel * 6
cityGroundY         = anchoredGroundLevel + cityLevel * 6
                    = sampledSurfaceY
```

The per-building water datum is also replaced with the active RealScale world's actual sea level, rather than retaining a fixed profile sea level. Multi-chunk buildings use the mean sampled height across their footprint so all sections share one datum. The active world's min/max build heights are queried rather than hard-coded.

### 3. Keep bridges and floor conditions on the same datum

For the verified 7.4.11 binary, the bridge Mixin redirects all five direct profile-ground reads and the single `BuildingInfo.groundLevel` read. Bridge placement and support endpoints use the anchored city-ground datum in the RealScale Overworld.

The condition Mixin also redirects the profile-ground reads used by Lost Cities' spawner and loot floor checks. Those checks use the current `BuildingInfo.groundLevel` in the RealScale Overworld, keeping floor-relative conditions consistent with the local terrain anchor. Other dimensions retain their original Lost Cities values.

### 4. Optional dependency behavior

- Lost Cities remains an optional dependency in `mods.toml`.
- The Mixin configuration is non-required and the target mixins are pseudo targets.
- Reflection failures are logged and do not prevent the world from loading.
- No Lost Cities classes are referenced at compile time.

## Validation status

The constructor injection point and bridge read counts were checked against the exact Lost Cities 7.4.11 binary.

The target environment is the DeceasedCraft 1.20.1 Forge pack. Broad Forge-version coverage is intentionally out of scope: CI now targets **Forge 47.4.28 only**.

Two focused workflows are used:

- `Forge 47.4.28 Build and Smoke Test`: builds and audits the exact target Forge JAR, then runs the standalone server/client smoke checks.
- `RealScale x Lost Cities 1.20.1 Worldgen Integration`: installs Forge 47.4.28 with the exact Lost Cities 7.4.11 Forge release, bootstraps the profile, and generates a deterministic RealScale Overworld for city-chunk and terrain-anchor checks.

A successful compile or ordinary Forge startup is not city-generation acceptance. The integration workflow must confirm that the RealScale Overworld resolves the intended Lost Cities profile, reaches actual city and building chunks, and records terrain-anchor samples where city ground equals the sampled RealScale surface. A newly built JAR must then be installed in the DeceasedCraft instance for visual and gameplay validation.

## Remaining in-game acceptance checks

- Confirm the log reports the selected surface profile being used for RealScale Overworld world generation.
- Generate fresh chunks in plains, rolling hills, steep slopes, mountain shoulders, valleys, and coastal terrain.
- Verify cities, buildings, streets, roads, and bridges appear in `minecraft:overworld`.
- Verify the separate `lostcities:lostcity` dimension remains unchanged.
- Measure cut/fill per column and ensure city generation does not flatten large-scale RealScale landforms.
- Verify road continuity across chunk borders and terrain transitions.
- Verify building foundations and bridge supports meet the local terrain.
- Keep tunnels and underground sections below the local surface.
- Preserve DeceasedCraft city density, district assets, loot configuration, and gameplay behavior.
- Check Distant Horizons LOD separately after near-field chunk generation passes.

For profile-specific tuning and full custom-asset verification, the DeceasedCraft `config/lostcities` directory and any pack-specific Lost Cities assets are still useful test inputs.
