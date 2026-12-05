# Underground bedded-cave preview

## Scope

This experiment adds a very low-amplitude, warped bedding signal to the **small-cave density only** in the hidden `realscale:cave_exploration_three_realms` preset.

It does not change the public Natural Automate profile, the four-layer Grand Overworld cave network, the large galleries/shafts, world height, sea level, fluids, block palette, ore generation, or the three dimension IDs.

## Density profile

The Cave Exploration preset now wraps the existing `realscale:realism_max/cave_core` density with the already-registered `realscale:strata` codec:

- period: 96 blocks;
- maximum density perturbation: 0.03;
- horizontal warp: cached 2D erosion noise at 0.008 X/Z scale;
- vertical noise scale: 0, so the warp is constant down a vertical column.

The sinusoidal bedding is warped horizontally by the regional erosion field. The intent is to produce subtle, gently folded bedding in small-cave boundaries rather than perfectly horizontal rings. The amplitude is intentionally low; this is an experiment in cave-space morphology, not a new rock-material system.

## What it is not

- It does not simulate sediment deposition, tectonics, metamorphism, dissolution, or fracture mechanics.
- It does not place new rock types, ores, fossils, or mineral veins.
- It does not claim to reproduce a measured geological cross-section.
- It does not add biome IDs or inject ecological biomes.

A true lithology model would need independently sourced geological maps, stratigraphic contacts, and measured validation. The current signal is only a controlled shape perturbation.

## Biome compatibility

The hidden Cave Exploration preset now follows the same terrain-first policy as the intended public profile:

```text
realscale:sky_ocean
  -> realscale:geo_wonders_opt_in
    -> minecraft:multi_noise (minecraft:overworld)
```

The existing vanilla or third-party biome source remains authoritative. The optional sky-island biome remains limited to the sky-island feature. No Natural Ecotone or Cave Depth biome source is injected by this preset.

## Isolation and validation

- `natural_automate.json` and `natural_automate_v2.json` keep their original `small_caves` density reference.
- Only the hidden Cave Exploration preset opts into `realscale:strata`.
- Static QA verifies the codec, bounded parameters, 2D warp, and biome-source delegation.
- The Cave Exploration CI workflow boots a separate NeoForge world, generates a real FULL chunk, saves the Anvil world, and checks all three dimension generator IDs.

Promotion into Natural Automate is blocked until a controlled A/B demonstrates better cave-wall morphology without degrading walkability, cave continuity, surface entrances, or world-generation performance.
