# RealScale Seasonal Climate Bridge — experimental

**Target:** Minecraft 1.21.1, NeoForge 21.1.249 and Serene Seasons 10.1.0.9. Base RealScale 2.0.0-preview.2-test.12. No Serene Seasons code or binaries are shipped.

## Why

Test.12's server precipitation redirect and Serene Seasons' redirect both target the same invocation in ServerLevel.tickPrecipitation. There is a second competing freeze redirect in Biome.shouldFreeze. Client precipitation and Level.isRainingAt have separate ownership issues. Increasing priority would silence one system, not integrate them.

## Implemented candidate architecture

- Native mode (Serene Seasons absent): original RealScale weather mixins, including Extended temperature, remain selected.
- Bridge mode (exact supported version): the four RealScale weather redirect mixins are disabled at Mixin selection time. Independent sea-level injection and uncached temperature invoker always remain active. Serene Seasons retains its own weather, snowfall, frost, snowmelt, crop, color and clock policy.
- Unknown Serene Seasons versions: competing RealScale weather redirects remain off, but the version-specific temperature bridge is off too; explicit startup warning states that Extended seasonal altitude correction is unavailable. Do not label this fully compatible.
- Scope only Serene Seasons' weather/temperature paths, using its original methods via MixinExtras WrapMethod, with finally restoration. All world/biome/block queries use physical coordinates. Inside the scope Biome.getTemperature is redirected at entry to RealScale's uncached height-adjusted temperature implementation, so Serene Seasons applies the original seasonal adjustment once, before its normal clamp. No second weather tick or arbitrary global season clock.
- World generation is static: WorldGenRegion temperature can be altitude-corrected but does not get a seasonal timer from the bridge. Ordinary dimensions keep the original temperature calls. No biome IDs, chunk generator, ore placements, save formats, or preset IDs change.
- Climate Inspector reads the optional public Serene Seasons calendar on refresh; the solar calculation consumes the same normalized year phase. The displayed local solar season is not a claim that Serene Seasons changes gameplay independently in the south. If the API is unavailable, label virtual fallback. Use actual sea level for the inspector lapse-rate report.

Coordinate contract:

| Physical Y (Extended) | Elevation relative to sea | Virtual climate Y |
| --- | ---: | ---: |
| -1905 | 0 | 63 |
| -1805 | 100 | 163 |
| -905 | 1000 | 1063 |
| 0 | 1905 | 1968 |
| 2031 | 3936 | 3999 |

Virtual Y is for the original height-temperature computation only. Values >2047 must not be packed into Minecraft BlockPos cache keys. Never use virtual positions for chunk, biome or block access.

## Next research mode (not implemented)

Geographic seasons should be opt-in, after native compatibility passes. Single Serene Seasons authoritative clock, normalized phase; local latitude from the active terrain climate profile (radial maps have no physical north/south assignment). For a true meridional geography, shift phase by half a year in the southern hemisphere and blend seasonal amplitude continuously across the equator. Avoid phase discontinuities at map wrap. A dry/wet regime should depend on the biome's precipitation policy, humidity and seasonal phase, with tag overrides for third-party biomes. Apply local phase consistently to temperature, colors, crop fertility, weather formation and melt; client/server must share seed/config/calendar; do not create a second season tick. Introduce geographic changes as a separate explicit mode and preserve original Serene Seasons policy by default. Evaluate normalized amplitudes in Minecraft temperature units (not Celsius), protect high-altitude permanent snow, and do not count worldgen latitude/altitude twice.

## Acceptance matrix

1. No Serene Seasons: launch client + dedicated server, both public presets, default Minecraft; compare precipitation and freeze/snow with test.12.
2. Exact Serene Seasons + matching GlitchCore: launch client + dedicated server, inspect REALSCALE_SEASON_MODE=SERENE_BRIDGE; no duplicate @Redirect / injection failures. Test.12's old JAR must be removed.
3. Use disposable worlds: lowland, mountains, extreme virtual Y >2047, cave roofs, rain/snow, ice and snowmelt, client visual vs server behavior. Repeat early/mid/late seasons; test generate_snow_ice false, excluded dimension, blacklisted/tropical biome, config changes, world reload and multiplayer.
4. Separate server-client synchronization and season calendar checks with nondefault season length/time commands. Crop fertility/foliage must remain original. Worldgen digest must remain stable across seasons except intentional runtime block changes; no new chunk loads attributable to the bridge.
5. Unknown Serene Seasons version: startup fallback with explicit warning; do not promise altitude-correct seasonal weather.
6. Existing Serene Seasons server/client precipitation differences (e.g. tropical override paths) remain upstream policy in this candidate; characterize them and design a unified opt-in precipitation rules layer rather than silently changing policy.
7. Performance: compare p95 MSPT, weather render frame time and allocation rate; this scope performs no world scan and no persistent per-block cache. Benchmark rather than promise zero overhead.

The source follows the public 1.21.1 Serene Seasons branch; verify exact released jar descriptors and transformed execution before stable status. Source unit tests and CI assembly do not constitute runtime verification.

References: 
- https://github.com/Glitchfiend/SereneSeasons/tree/1.21.1/common/src/main/java/sereneseasons
- https://modrinth.com/mod/serene-seasons/version/pHEgQQUE
- https://github.com/LlamaLad7/MixinExtras
