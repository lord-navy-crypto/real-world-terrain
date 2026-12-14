#!/usr/bin/env python3
"""8 actual underground biome ids and ore-safe source checks, not only decorations."""
import json
import unittest
from pathlib import Path

R=Path(__file__).resolve().parents[1]
DATA=R/"neoforge/src/main/resources/data/realscale"
JAVA=R/"neoforge/src/main/java/org/realscale/neoforge"
CAVES=(
    "damp_limestone_caverns","deep_fungal_caverns","dry_karst_caves",
    "underground_springs","volcanic_caverns","glacial_subsurface",
    "glowing_moss_grottos","fossil_limestone_caves",
)

def load(path):return json.loads(path.read_text())

class RealCaveBiomeTests(unittest.TestCase):
    def test_eight_cave_biomes_are_runtime_generatable(self):
        registry=(JAVA/"RealScaleMod.java").read_text()
        self.assertIn('"cave_depth_habitats"',registry)
        self.assertIn("CaveDepthBiomeSource.CODEC",registry)
        math=(JAVA/"CaveBiomeRegionMath.java").read_text()
        for biome in CAVES:
            self.assertTrue((DATA/f"worldgen/biome/{biome}.json").is_file(),biome)
            self.assertIn('"'+biome+'"',(JAVA/"CaveDepthBiomeSource.java").read_text())
        self.assertIn('original.equals("deep_dark")',math)
        self.assertIn('original.endsWith("ocean")',math)
        self.assertIn('original.contains("river")',math)
        self.assertIn("Math.floorDiv(quartX,12)",math)
        self.assertIn("Math.floorDiv(quartZ,12)",math)
        self.assertIn("Math.floorDiv(quartY,8)",math)

    def test_custom_cave_biomes_retain_vanilla_ore_carver_and_spawns(self):
        for name in CAVES:
            with self.subTest(name=name):
                biome=load(DATA/f"worldgen/biome/{name}.json")
                ore_stage=biome["features"][6]
                self.assertGreaterEqual(len(ore_stage),28)
                self.assertIn("minecraft:ore_diamond",ore_stage)
                self.assertIn("minecraft:ore_iron_middle",ore_stage)
                self.assertTrue(any(x in ore_stage for x in ("minecraft:ore_copper", "minecraft:ore_copper_large")),name)
                self.assertIn("minecraft:amethyst_geode",biome["features"][2])
                self.assertIn("minecraft:monster_room",biome["features"][3])
                self.assertIn("minecraft:spring_water",biome["features"][8])
                self.assertIn("minecraft:cave",biome["carvers"]["air"])
                self.assertIn("minecraft:canyon",biome["carvers"]["air"])
                self.assertTrue(biome["spawners"]["monster"])
                self.assertTrue(biome["spawners"]["ambient"])
                self.assertIn("grass_color",biome["effects"])
                self.assertIn("water_fog_color",biome["effects"])
                self.assertEqual(len(biome["features"]),11)

    def test_new_cave_palette_and_visual_geology_are_distinct(self):
        self.assertEqual(len(CAVES),8)
        glow=load(DATA/"worldgen/biome/glowing_moss_grottos.json")
        fossil=load(DATA/"worldgen/biome/fossil_limestone_caves.json")
        self.assertNotEqual(glow["effects"]["fog_color"],fossil["effects"]["fog_color"])
        self.assertNotEqual(glow["effects"]["water_color"],fossil["effects"]["water_color"])
        code=(JAVA/"CaveMarineHabitatFeature.java").read_text()
        self.assertIn("CAVE_GLOW",code)
        self.assertIn("CAVE_FOSSIL",code)
        self.assertIn("BlockStateProperties.DOWN,true",code)
        self.assertIn("Blocks.DEAD_BRAIN_CORAL_FAN",code)
        self.assertIn("Blocks.DEAD_HORN_CORAL_FAN",code)
        self.assertIn("fan.getFluidState().is(FluidTags.WATER)",code)
        self.assertIn("fan.canSurvive(w,water)",code)
        self.assertIn("Blocks.POINTED_DRIPSTONE",code)
        self.assertIn("spike.canSurvive(w,p)",code)

    def test_shared_cave_layer_in_canonical_presets_and_legacy_preservation(self):
        presets=DATA/"worldgen/world_preset"
        experiment=load(presets/"tva_cave_ocean_ecology_test_three_realms.json")
        sacred=load(presets/"tva_sacred_timeline_three_realms.json")
        e=experiment["dimensions"]["minecraft:overworld"]["generator"]
        s=sacred["dimensions"]["minecraft:overworld"]["generator"]
        self.assertEqual(e["settings"],s["settings"])
        self.assertEqual(e["type"],"minecraft:noise")
        self.assertEqual(e["biome_source"]["type"],"realscale:sky_ocean")
        self.assertEqual(e["biome_source"]["source"]["type"],"realscale:natural_ecotones")
        inside=e["biome_source"]["source"]["source"]
        self.assertEqual(inside["type"],"realscale:cave_depth_habitats")
        self.assertEqual(inside["source"],s["biome_source"]["source"]["source"])
        self.assertEqual(experiment["dimensions"]["minecraft:the_nether"],
                         sacred["dimensions"]["minecraft:the_nether"])
        self.assertEqual(experiment["dimensions"]["minecraft:the_end"],
                         sacred["dimensions"]["minecraft:the_end"])

        # Historical preset graphs are unchanged for existing-world compatibility.
        for legacy in ("tva_sacred_timeline_three_realms","tva_measured_three_realms",
                       "tva_alpine_three_realms","tva_canyon_three_realms"):
            p=load(presets/(legacy+".json"))
            self.assertNotIn("cave_depth_habitats",json.dumps(p))

        # The public Natural Automate preset is terrain-first. It preserves
        # the underlying multi-noise source and only keeps the optional sky
        # GeoWonders terrain decorator and shared tag-driven compatibility layer.
        public=load(presets/"natural_automate_three_realms.json")
        public_source=public["dimensions"]["minecraft:overworld"]["generator"]["biome_source"]
        self.assertEqual(public_source["type"],"realscale:compatibility")
        wonders=public_source["source"]
        self.assertEqual(wonders["type"],"realscale:geo_wonders_opt_in")
        self.assertEqual(wonders["source"],{
            "preset":"minecraft:overworld","type":"minecraft:multi_noise"
        })
        self.assertNotIn("natural_ecotones",json.dumps(public))
        self.assertNotIn("cave_depth_habitats",json.dumps(public))

        # The hidden Natural baseline remains available as an explicit
        # ecotone diagnostic preset; it is not in the public world menu.
        hidden_natural=load(presets/"natural_three_realms.json")
        hidden_source=hidden_natural["dimensions"]["minecraft:overworld"]["generator"]["biome_source"]
        self.assertEqual(hidden_source["type"],"realscale:sky_ocean")
        self.assertEqual(hidden_source["source"]["type"],"realscale:natural_ecotones")
        self.assertEqual(hidden_source["source"]["source"],{
            "preset":"minecraft:overworld","type":"minecraft:multi_noise"
        })

        # Fitted legacy profiles keep their explicit, opt-in ecology/cave stack.
        for canonical in ("alpine_three_realms","canyon_three_realms",
                          "glacial_three_realms","volcanic_three_realms",
                          "karst_three_realms","dune_three_realms"):
            p=load(presets/(canonical+".json"))
            chain=p["dimensions"]["minecraft:overworld"]["generator"]["biome_source"]
            self.assertEqual(chain["type"],"realscale:sky_ocean")
            chain=chain["source"]
            self.assertEqual(chain["type"],"realscale:geo_wonders_opt_in")
            chain=chain["source"]
            self.assertEqual(chain["type"],"realscale:natural_ecotones")
            chain=chain["source"]
            self.assertEqual(chain["type"],"realscale:cave_depth_habitats")

        menu=load(R/"neoforge/src/main/resources/data/minecraft/tags/worldgen/world_preset/normal.json")
        self.assertEqual(menu["values"],["realscale:natural_automate_three_realms","realscale:extended_terrain"])
    def test_warm_reef_has_waterlogged_coral_and_temperate_seagrass(self):
        java=(JAVA/"CaveMarineHabitatFeature.java").read_text()
        for coral in ("TUBE_CORAL_FAN","BRAIN_CORAL_FAN","BUBBLE_CORAL_FAN",
                      "FIRE_CORAL_FAN","HORN_CORAL_FAN"):
            self.assertIn("Blocks."+coral,java)
        self.assertIn("Blocks.SEAGRASS",java)
        self.assertIn("BlockStateProperties.WATERLOGGED",java)
        self.assertIn("plant.getFluidState().is(FluidTags.WATER)",java)
        self.assertIn("naturalSeabed(substrate)",java)
        self.assertNotIn("Blocks.SPONGE",java)
        for coral in ("DEAD_BRAIN_CORAL_FAN","DEAD_HORN_CORAL_FAN"):
            self.assertIn("Blocks."+coral,java)
        self.assertIn("fan.canSurvive(w,water)",java)
        self.assertIn("fan.getFluidState().is(FluidTags.WATER)",java)
        self.assertIn("Blocks.POINTED_DRIPSTONE",java)
        self.assertIn("Blocks.GLOW_LICHEN",java)
        self.assertIn("Blocks.BONE_BLOCK",java)

if __name__=="__main__":
    unittest.main()
