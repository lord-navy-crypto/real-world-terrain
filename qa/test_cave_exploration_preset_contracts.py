"""Keep experimental cave geometry strictly isolated from existing saved worlds."""
import json
import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
J=ROOT/"neoforge/src/main/java/org/realscale/neoforge"
D=ROOT/"neoforge/src/main/resources/data/realscale/worldgen"

class CaveExplorationPresetContracts(unittest.TestCase):
    def test_natural_automate_and_cave_exploration_enable_gallery_v2(self):
        enabled={"natural_automate_v2.json","tva_cave_exploration.json"}
        legacy=json.loads((D/"noise_settings/natural_automate.json").read_text())
        self.assertFalse(legacy["noise_router"]["final_density"].get("gallery_v2",False))
        for path in (D/"noise_settings").glob("*.json"):
            data=json.loads(path.read_text())
            node=data.get("noise_router",{}).get("final_density")
            if not isinstance(node,dict) or node.get("type")!="realscale:grand_overworld_caverns":
                continue
            with self.subTest(settings=path.name):
                self.assertIs(node.get("gallery_v2",False),path.name in enabled)
                if path.name in enabled:
                    self.assertEqual(data["noise"]["height"],2096)
                    self.assertEqual(data["noise"]["min_y"],-64)

    def test_new_world_keeps_three_realm_ids_and_old_world_stays_unchanged(self):
        world=json.loads((D/"world_preset/cave_exploration_three_realms.json").read_text())
        natural=json.loads((D/"world_preset/natural_three_realms.json").read_text())
        self.assertEqual(set(world["dimensions"]),{
            "minecraft:overworld","minecraft:the_nether","minecraft:the_end"})
        self.assertEqual(world["dimensions"]["minecraft:the_nether"],
                         natural["dimensions"]["minecraft:the_nether"])
        self.assertEqual(world["dimensions"]["minecraft:the_end"],
                         natural["dimensions"]["minecraft:the_end"])
        self.assertEqual(world["dimensions"]["minecraft:overworld"]["generator"]["settings"],
                         "realscale:tva_cave_exploration")
        self.assertEqual(natural["dimensions"]["minecraft:overworld"]["generator"]["settings"],
                         "realscale:tva_natural_smoothed")
        # Cave Exploration remains terrain/cave focused. Its biome source
        # delegates to vanilla multi-noise instead of injecting RealScale's
        # ecological or cave-habitat biome families.
        source=world["dimensions"]["minecraft:overworld"]["generator"]["biome_source"]
        self.assertEqual(source["type"],"realscale:sky_ocean")
        self.assertEqual(source["source"]["type"],"realscale:geo_wonders_opt_in")
        self.assertEqual(source["source"]["source"],{
            "preset":"minecraft:overworld","type":"minecraft:multi_noise"
        })
        self.assertNotIn("natural_ecotones",json.dumps(source))
        self.assertNotIn("cave_depth_habitats",json.dumps(source))
        normal=json.loads((ROOT/"neoforge/src/main/resources/data/minecraft/tags/worldgen/world_preset/normal.json").read_text())
        extended=json.loads((ROOT/"neoforge/src/main/resources/data/minecraft/tags/worldgen/world_preset/extended.json").read_text())
        self.assertNotIn("realscale:cave_exploration_three_realms",normal["values"])
        self.assertNotIn("realscale:cave_exploration_three_realms",extended["values"])


    def test_bedded_cave_density_is_opt_in_and_does_not_change_public_natural(self):
        preview=json.loads((D/"noise_settings/tva_cave_exploration.json").read_text())
        small=preview["noise_router"]["final_density"]["small_caves"]
        self.assertEqual(small["type"],"realscale:strata")
        self.assertEqual(small["base"],"realscale:realism_max/cave_core")
        self.assertEqual(small["strength"],0.03)
        self.assertEqual(small["period"],96)
        self.assertEqual(small["warp"]["type"],"minecraft:cache_2d")
        self.assertEqual(small["warp"]["argument"],{
            "type":"minecraft:noise","noise":"minecraft:erosion",
            "xz_scale":0.008,"y_scale":0
        })

        # The public and legacy Natural Automate settings retain their
        # original cave-core signal bit-for-bit; this is only an experiment.
        for name in ("natural_automate.json","natural_automate_v2.json"):
            data=json.loads((D/"noise_settings"/name).read_text())
            with self.subTest(settings=name):
                self.assertEqual(
                    data["noise_router"]["final_density"]["small_caves"],
                    "realscale:realism_max/cave_core"
                )

        registration=(J/"RealScaleMod.java").read_text()
        strata=(J/"StrataDensity.java").read_text()
        math=(J/"GeoMath.java").read_text()
        self.assertIn(
            'fromNamespaceAndPath("realscale", "strata"), StrataDensity.MAP_CODEC',
            registration
        )
        self.assertIn("GeoMath.strata(",strata)
        self.assertIn("Math.sin(2.0*Math.PI*(y+warpOffset)/period)",math)
        self.assertIn("Codec.doubleRange(0.0,0.06)",strata)
        self.assertIn("Codec.intRange(24,128)",strata)

    def test_legacy_codec_defaults_off_and_extra_caves_have_safe_bounds(self):
        codec=(J/"GrandOverworldCaverns.java").read_text()
        geo=(J/"GrandOverworldCaveDesignV2.java").read_text()
        self.assertIn('Codec.BOOL.optionalFieldOf("gallery_v2",false)',codec)
        self.assertIn("galleryV2?computeExpanded(ctx):computeUnprofiled(ctx)",codec)
        self.assertIn("componentMaskForColumn(x,z)",codec)
        self.assertIn("mayTouchColumn(x,y,z,extraMask)",codec)
        self.assertIn("strengthFromColumn(",codec)
        self.assertIn("COLUMN_SLOTS=2048",geo)
        self.assertIn("caveV2ColumnCacheProbe",geo)
        self.assertIn("caveV2FeatureEvaluations",geo)
        self.assertIn("MIN_EXTRA_Y=0,MAX_EXTRA_Y=1600",geo)
        self.assertIn("ThreadLocal.withInitial",geo)
        self.assertIn("geometryFitsInsideCell",geo)
        self.assertIn("tunnelStrength(",geo)
        workflow=(ROOT/".github/workflows/cave-exploration-world.yml").read_text()
        self.assertIn("Cave Exploration experimental saved-world generation",workflow)
        self.assertIn("cave_exploration_world_boot.py",workflow)

if __name__=="__main__":unittest.main()
