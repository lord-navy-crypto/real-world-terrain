# Shared terrain-first ecosystem interoperability

Natural Automate and Extended Terrain both use `realscale:compatibility` on the Overworld. Natural Automate retains its optional identity GeoWonders decorator inside it. Both retain native `minecraft:multi_noise` as the source of the initial climate/biome decision; neither new public preset has a sky-ocean decorator. Hidden old diagnostic presets and all existing serialized sources remain readable; old saves are not migrated automatically.

## Priority and climate safety

- First query the original generic `BiomeSource.CODEC` delegate. Any native non-Minecraft result is returned **unchanged** (including native TerraBlender/Lithostitched/data-pack integrations and deliberately configured transition biomes).
- Only a vanilla climate anchor with a configured candidate group may use the secondary weighted regional chooser. With eligible external and RealScale candidates, the new public preset weights are **40% external / 30% vanilla / 30% RealScale**. Each configured weight is between 0 and 100; external + RealScale must not exceed 100, with vanilla receiving the remainder. Legacy serialized sources that omit the two fields retain their historical 65/30/5 defaults; the two new public presets set both fields explicitly. Missing candidate weights fall back to the vanilla anchor; they do not increase the own-mod share. These are patch selection weights, not measured percentages of total world area. Native source selection, climate suitability and mod availability alter achieved shares.
- Candidate IDs come from 22 appendable biome tags, not an indiscriminate registry dump. Standard tag entries and optional named biome IDs cover representative Biomes O' Plenty, Regions Unexplored, Oh The Biomes We've Gone, Terralith and cave expansions. Missing IDs are optional, not hard dependencies. Actual tag membership and installed release IDs vary; inspect the startup pool report. Within a candidate group the external roll selects a namespace uniformly, then a biome inside it, so a 100-biome mod cannot automatically erase a 5-biome mod.
- Candidate holders must be registered and include `#minecraft:is_overworld`. Land candidates must match precipitation and temperature (+/-0.35; freezing-side parity), cannot be tagged ocean/river/beach/cave. Ocean fallback must use explicit warm/temperate/cold/frozen groups as well as matching shallow/deep ocean and climate (no broad ocean lottery because base biome temperature is not a complete multi-noise marine classification); native rivers, beaches, Deep Dark and mushroom islands are protected. Cave candidates only map from vanilla lush/dripstone cave climate anchors. Cave geometry and true roof/floor recognition remain independent of biome ID; a biome palette is not proof of an open cave.
- Region selection uses seeded, jittered Voronoi cells of 128 quart blocks (~512 horizontal blocks); it is deterministic across chunk borders and does not sample remote chunks. Caves use additional 256-block sea-relative strata. No candidate pool => direct native delegation. The sorted immutable pool is built lazily per anchor, with a bounded per-thread patch cache. Change candidate tags before creating a world or restart/recreate test worlds; dynamic hot-reload cache invalidation is not certified.
- Surface ecology is distinct from terrain shape. Limited own candidates include montane mist forest, Congo peat swamp forest and suitable cave habitats. Other rare RealScale ecosystems are not assigned to arbitrary regions.
- Explicit ecotone exceptions: the existing `realscale:natural_ecotones` codec can be nested **inside** the compatibility source (for Natural Automate, inside its GeoWonders identity layer) with `"local_surface_only": true` to use local density-depth, not raw Y. It preserves native external results and only matches actual vanilla-neighbor boundaries using existing narrow rules. Its default legacy mode is unchanged; it is not enabled by default in either new public preset to avoid unnecessary boundary scans. Transition results bypass the 40/30/30 weighting. No ordinary fallback tag should contain a transition biome unless a pack author deliberately chooses otherwise.

## Datapack adapter API

To introduce an additional eligible forest, add it to
`data/realscale/tags/worldgen/biome/compat/woodland.json`:

```json
{"replace":false,"values":[{"id":"another_mod:temperate_forest","required":false}]}
```

Register this same biome under `data/minecraft/tags/worldgen/biome/is_overworld.json`
if the biome mod does not already do so. The installed biome retains its original feature, carver and spawn lists; RealScale does not copy or synthesize a replacement biome. A pack can append/replace each climate tag independently, or override the preset's `fallback_biomes` map, `external_chance`, `realscale_chance`, or `patch_quarts`. Original native selections are never suppressed. Use the `REALSCALE_COMPAT_POOL` log to audit candidate namespace/count by vanilla anchor.

For structures: keep external structure and structure-set registration intact; use the structure mod's `has_structure/...` biome tags or explicit biome lists to opt eligible biomes into compatible structures. The compatibility source advertises possible tag holders to Minecraft so the feature sorter and structure selection know about them. It does **not** force a desert temple into a glacier or duplicate placement sets. NeoForge biome modifiers still operate normally on original holder IDs and tags; preserve feature ordering to avoid cycle violations.

For dimensions: separate registered dimensions keep their own generators and biome sources. The public preset changes only the Overworld source; Nether and End graphs remain as before, and no Nether/End/external dimension-only biome is imported by unfiltered registry scanning. A full replacement for the existing Nether/End or an unrelated Overworld generator requires an explicit preset/data-pack adapter.

Surface materials: native mod hooks that apply to custom generators may still work. RealScale owns its noise settings' surface rules, so mods that only alter the vanilla settings or check its exact generator/source class are not automatically guaranteed. Preserve RealScale's bedrock, terrain and sea-level constraints; a pack author can add biome-specific external surface-rule entries to the two noise settings, with the required mod's block IDs only when installed. Do not inject unverifiable block IDs or replace a whole external noise router. TerraBlender and Lithostitched surface/carver integration must be tested with their exact installed versions.

## Representative compatibility matrix (research and test targets, not certified)

| Type | Representative projects on/around NeoForge 1.21.1 | Path |
|---|---|---|
| Biome / climate | [TerraBlender](https://github.com/Glitchfiend/TerraBlender), [Biomes O' Plenty](https://biomesoplenty.wiki.gg/wiki/Redwood_Forest), [Oh The Biomes We've Gone](https://modrinth.com/mod/oh-the-biomes-weve-gone/version/2.4.6-NeoForge), [Regions Unexplored](https://modrinth.com/mod/regions-unexplored/changelog) | maintain native delegate; optional climate-tag fallback |
| Biome/terrain datapack | [Terralith](https://modrinth.com/datapack/terralith?version=1.21.1), Lithostitched | promote eligible biome IDs; full competing density/surface graphs need adapters |
| Structures | [Repurposed Structures](https://modrinth.com/mod/repurposed-structures-forge), [YUNG's Better Dungeons](https://modrinth.com/mod/yungs-better-dungeons?g=1.21.1) | preserve structure sets, jigsaw pools, biome tags; test actual starts |
| Cave | [YUNG's Cave Biomes](https://www.curseforge.com/minecraft/mc-mods/yungs-cave-biomes), [YUNG's Better Caves](https://www.curseforge.com/minecraft/mc-mods/yungs-better-caves) | native biome injection / cave-tag fallback; carvers or replacement cave graphs need real terrain tests |
| Dimension | [The Aether](https://modrinth.com/mod/aether/version/1.21.1-1.5.8-neoforge), Twilight Forest | independent dimension registration, no compulsory Overworld mixing |

Regions Unexplored uses different libraries depending on release (older TerraBlender, newer Lithostitched), so do not declare all versions interchangeable. External overworld/Nether/End replacers may conflict; exact modpack versions matter.

## Validation

Source/pure Java tests assert both public presets share maps and weights, optional entries, protected domains, deterministic coherent patches, vanilla fallbacks, and no sky islands. New CI runs both presets with a synthetic external datapack containing registered surface/cave biomes, an actual igloo structure set and independent dimension. It checks saved FULL Anvil biome palettes, structure starts and dimension registration. This is an interface fixture, not evidence that BOP, RU, BWG, Terralith, YUNG or Aether binaries are certified. Run individual modpack matrices for actual saved distributions, surface materials, cave air/roof/fluids, ore placement, structure grounding, portals and performance before release.
