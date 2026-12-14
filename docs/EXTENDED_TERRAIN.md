# Extended Terrain — experimental 4064-block relief world

Minecraft Java 1.21.1 / NeoForge 21.1.x. **New disposable worlds only. Do not migrate existing worlds or reuse worlds from the earlier draft with sea level 63.**

## Coordinate contract

| | Natural Automate | Extended Terrain |
|---|---:|---:|
| Minimum Y | -64 | -2032 |
| Highest block Y | 2031 | 2031 |
| Sea level | 63 | -1905 |
| Blocks below sea level | 127 | 127 |
| Blocks at/above sea level | 1969 | 3937 |
| Total vertical blocks | 2096 | 4064 |

Minecraft requires section-aligned minimum and height. Bedrock remains at the bottom (Y=-2032 in this preset). The additional 1968 blocks are allocated to **above-sea relief and sky**, not an extra subterranean crust. Sea-relative lowland and negative elevations are preserved; existing terrain relief above 256 blocks is amplified at 2.1 times the old highland slope, capped at 3872 blocks above sea (Y=1967), reserving sky headroom. This is a design cap, not a claim every seed generates summits there. The original horizontal landform signal is retained.

For original height signal h, altitude = min(3872, 128h + 1.1 max(0,128h-256)); base density = (altitude + sea-y)/128. The local depth is 128 times base density. A mountain cave can be underground at positive world Y, while a negative-Y valley surface is outdoors. The existing V2 grand cave topology uses translated / inverse-expanded elevation coordinates, with a ~31-block density roof guard, rare deliberate land entrances, and bedrock margin. Small caves operate inside physical rock. Cave habitat placement uses local solid surface, actual dry air and natural support, bounded searches, and no forced biome reclassification.

## Compatibility contract

- Legacy Natural Automate dimension, noise and density IDs are unchanged; its new-world preset uses the shared compatibility source and disables sky islands. Existing serialized sources remain readable; menu includes both profiles. Nether and End definitions match the previous preset.
- Extended Terrain uses the same shared compatibility wrapper over native Overworld multi-noise as Natural Automate, with prioritized climate-tag candidates and no Sky Ocean wrapper. Native external selections remain unchanged. See [shared compatibility](TERRAIN_FIRST_BIOME_COMPATIBILITY.md).
- For the exact Extended settings ID and dimensions, standard Minecraft `VerticalAnchor.absolute` worldgen resolution translates legacy Y values by -1968 (e.g. old Y=0 becomes -1968). This applies to standard height-based placements, providers and surface rules that use that context. `above_bottom` and `below_top` retain their semantics. For Extended-specific datapacks, use bottom/top-relative anchors for physical placement; absolute anchors have legacy semantics. Mods that bypass the anchor system, use their own generator, or use literal absolute Y need manual adapters. Third-party surface rules installed only in vanilla settings are not automatically copied.
- Native ore placements are kept rather than duplicated. Optional configured-ore tags `#realscale:extended_shallow_ores` and `#realscale:extended_deep_ores` sample translated legacy mining bands; `#realscale:extended_mountain_ores` samples actual new mountain rock. Tags default empty and accept only ore/scattered-ore types. Modest native iron/coal supplements are restricted to mountains above 256 blocks of elevation, under local solid surface. Rare lowland ores retain native settings.
- The aquifer fluid picker moves the global lava table with the legacy sea-relative reference (Y=-2022); there is no additional deep-dry domain. Local aquifer noise remains enabled. Real water/lava and ocean-floor checks are required.
- Temperature's elevation gradient, mountain basin warming and the river highland threshold use the new sea reference. Runtime sea level, standard aquatic depth checks, slime's three fixed altitude comparisons, biome freeze/snow tests, server and client precipitation, and the initial mob generation surface-biome lookup now have scoped Extended adapters. Original random/light/fluid/spawn constraints stay intact. Weather temperature invokes the original uncached calculation at virtual legacy altitude (avoids packed-position aliasing at high elevations). These hooks require actual dedicated-server and client Mixin/behavior verification. The legacy climate inspector's displayed Y=63 reference is not yet adapted; display coordinates remain world coordinates.
- Cave habitat scans are bounded, skip above-surface sampling and respect natural floor and fluid checks. This does not guarantee a connected network in every mountain or exact replication of shallow noise geometry.
- DH/Chunky and client clipmap: existing optimized legacy clipmap is not enabled for this profile. Full height almost doubles addressable sections; profile generation, lighting, memory and packet cost before declaring stable.

## Validation gate before stable or merge

1. Source/config regressions and full NeoForge Gradle build.
2. Boot at least three new seeds; inspect saved Anvil sections at min/max, bedrock/deepslate, no sky islands, ocean depth, dry/wet caves and mountain profiles. Compare sea-relative elevation and underground depths with Natural Automate.
3. Sample lowlands, ocean and mountains; validate native diamond/iron/coal and other ore distribution, cave openings, walkable tunnels, roof integrity and natural fluid boundaries. Check saves/reloads and chunk-border continuity.
4. Repeat with representative biome, structure, and ore mods. Verify actual resulting IDs/features and structures in saved chunks, audit raw-Y config and custom surface adapters.
5. Test dedicated server memory/latency, DH/Chunky and Sodium client compatibility. Do not claim stable until these checks pass.

## Vertical Ecology API and physical relief calibration

`VerticalEcology` exposes dimension-scoped `seaLevel`, `elevation`, `legacyY`, `physicalY`, `localDepth`, caller-selected `solidSurfaceY`, and world-aware precipitation/temperature helpers. The physical position remains unchanged. Use local solid-surface depth plus real air/roof/fluid checks for caves; use elevation for altitude-based rules. For worldgen contexts continue to use the existing settings-ID anchor adapter. Custom literal-Y predicates, exact-class generator hooks, context-free temperature calls (e.g. ruined portal cold variants, external temperature surface rules), and third-party mixins are not universally intercepted; mod authors should call the API or provide scoped adapters. The ordinary 40/30/30 compatibility weights and Natural Automate are unchanged.

The additional height preserves the 127-block below-sea band, not the ocean-depth distribution of Earth. The highland curve is a selective relief expansion (unchanged <=256 blocks; slope 2.1 above; cap 3872). Example original elevations 100, 256, 500, 1000, 1500, 1900 map to 100, 256, 768.4, 1818.4, 2868.4, 3708.4. This is not a fitted global elevation histogram. NOAA ETOPO1 gives mean land elevation 797 m and Everest 8848 m (historical model); scaling Everest to 3872 implies a reference mean near 349 blocks, not an imposed target for every seed. Reference: https://www.ncei.noaa.gov/sites/default/files/2023-01/Hypsographic%20Curve%20of%20Earth%E2%80%99s%20Surface%20from%20ETOPO1.pdf

Generate matched regions in both presets for identical seeds, then run `python3 qa/neoforge/audit_paired_relief.py NATURAL_WORLD EXTENDED_WORLD`. It reports matched FULL saved columns, land area fraction, land mean/median/p90/p99/max, selected elevation bands, and mean lowland/highland deltas from actual OCEAN_FLOOR heightmaps. Sampling must include varied landforms and seeds before calibration. Neither the nominal cap nor a deterministic formula proves the Earth-like land distribution; no ocean deepening or 1:1 Earth claim.
