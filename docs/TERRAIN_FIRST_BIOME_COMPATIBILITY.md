# Terrain-first biome compatibility contract

## Public preset policy

The public `realscale:natural_automate_three_realms` preset owns terrain generation, not ecological biome proliferation.

Its Overworld biome-source chain is:

```text
realscale:sky_ocean
  -> realscale:geo_wonders_opt_in
    -> minecraft:multi_noise (minecraft:overworld)
```

The original multi-noise source remains the source of ordinary surface and underground biome selection. The two outer wrappers are decorators:

- `GeoWondersBiomeSource` is an identity wrapper. It delegates both possible-biome collection and every biome query unchanged; it adds no biome IDs.
- `SkyOceanBiomeSource` delegates the wrapped source everywhere except actual sky-island locations. Its possible-biome list is the wrapped source plus the single `realscale:sky_blossom_isles` biome.

The public preset does **not** wrap `NaturalEcotoneBiomeSource` or `CaveDepthBiomeSource`. The 60 ecotone and 8 cave-habitat biome families remain opt-in in hidden diagnostic/legacy presets; they are not injected into the public Natural Automate biome source.

## Compatibility contract

1. Do not replace a modded or datapack-provided `BiomeSource` with a RealScale-specific list.
2. Decorators must accept the generic `BiomeSource.CODEC`, preserve `possibleBiomes()`, and delegate `getNoiseBiome()` unchanged outside their explicitly documented terrain feature.
3. Do not add biome IDs to the public source to represent mountain, canyon, glacier, karst, river, coast, or other landforms. Those belong in the terrain density, surface, hydrology and geology systems.
4. Keep the terrain density graph independent of biome IDs. A biome mod should be able to change the biome source without changing RealScale's heightfield.
5. Third-party biome sources must still be supplied through their own supported integration (for example, a compatible multi-noise region/data-pack integration). RealScale's generic decorator can preserve such a source when nested as its `source`; it cannot automatically discover an unrelated source that the world preset never selects.
6. Preserve the existing optional sky-island biome only for the sky-island terrain feature. Do not use it as a general ecological transition mechanism.

## Surface-rule compatibility

The current RealScale noise settings still own their global surface-rule graph. The public biome-source change ensures third-party biomes can be selected, but it does not automatically import arbitrary third-party surface rules. Future surface compatibility work should prefer standard biome tags and conservative fallbacks, with saved-block tests for vanilla and modded biome IDs. Do not claim complete surface-rule interoperability from biome-source pass-through alone.

## Validation

- Audit the public preset JSON and both world-preset menu tags.
- Verify the public chain contains no ecotone or cave-depth wrapper.
- Verify identity wrappers delegate the underlying source and add no biome registry entries.
- Boot a real server and verify saved chunks still contain the expected vanilla biome set.
- In a dedicated compatibility matrix, add a supported modded biome source and confirm its IDs survive through the decorator chain.
- Compare saved terrain heightmaps and density values before/after: biome-source policy must not alter terrain geometry.

## Extended Terrain experimental profile

The second public preset uses the native `minecraft:multi_noise` source directly without decorators. Sky islands are disabled for that profile. The 4064-block world has generator-guarded supplemental mountain ores and local cave habitat placements using the standard Overworld biome tag; legacy sources, external registry injections and structure features remain intact. Standard absolute worldgen anchors are translated only in Extended Terrain, while custom raw-Y integrations need auditing. See [Extended Terrain](EXTENDED_TERRAIN.md) for limitations and validation gates.
