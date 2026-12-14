#!/usr/bin/env python3
"""Public terrain preset must preserve the source biome ecosystem."""
import json
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
DATA=ROOT/"neoforge/src/main/resources/data/realscale"
JAVA=ROOT/"neoforge/src/main/java/org/realscale/neoforge"


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


class TerrainFirstBiomeCompatibilityTests(unittest.TestCase):
    def test_public_natural_automate_uses_shared_compat_not_forced_ecotone_or_depth_wrappers(self):
        preset=load(DATA/"worldgen/world_preset/natural_automate_three_realms.json")
        source=preset["dimensions"]["minecraft:overworld"]["generator"]["biome_source"]
        self.assertEqual(source["type"],"realscale:compatibility")
        self.assertEqual(source["source"]["type"],"realscale:geo_wonders_opt_in")
        self.assertEqual(source["source"]["source"],{
            "preset":"minecraft:overworld","type":"minecraft:multi_noise"
        })
        serialized=json.dumps(preset)
        self.assertNotIn("natural_ecotones",serialized)
        self.assertNotIn("cave_depth_habitats",serialized)

    def test_sky_ocean_wrapper_delegates_any_biome_source_and_adds_only_one_island_biome(self):
        java=(JAVA/"SkyOceanBiomeSource.java").read_text(encoding="utf-8")
        self.assertIn('BiomeSource.CODEC.fieldOf("source")',java)
        self.assertIn("Stream.concat(source.possibleBiomes().stream(),Stream.of(blossomIsle)).distinct()",java)
        self.assertIn("return source.getNoiseBiome(quartX,quartY,quartZ,sampler)",java)
        self.assertIn('fromNamespaceAndPath("realscale","sky_blossom_isles")',java)

    def test_geo_wonders_wrapper_is_identity_and_does_not_expand_biome_registry(self):
        java=(JAVA/"GeoWondersBiomeSource.java").read_text(encoding="utf-8")
        self.assertIn('BiomeSource.CODEC.fieldOf("source")',java)
        self.assertIn("return source.possibleBiomes().stream()",java)
        self.assertIn("return source.getNoiseBiome(x,y,z,sampler)",java)
        self.assertNotIn("getOrThrow",java)

    def test_ecotone_and_cave_biome_codecs_remain_opt_in_not_public_defaults(self):
        preset=load(DATA/"worldgen/world_preset/natural_automate_three_realms.json")
        source=preset["dimensions"]["minecraft:overworld"]["generator"]["biome_source"]
        chain=[]
        while isinstance(source,dict) and "type" in source:
            chain.append(source["type"])
            source=source.get("source")
        self.assertEqual(chain,[
            "realscale:compatibility",
            "realscale:geo_wonders_opt_in",
            "minecraft:multi_noise",
        ])
        self.assertNotIn("realscale:natural_ecotones",chain)
        self.assertNotIn("realscale:cave_depth_habitats",chain)

    def test_public_world_menu_preserves_natural_automate_and_adds_extended_terrain(self):
        tag=load(ROOT/"neoforge/src/main/resources/data/minecraft/tags/worldgen/world_preset/normal.json")
        self.assertEqual(tag["values"],["realscale:natural_automate_three_realms","realscale:extended_terrain"])


if __name__=="__main__":
    unittest.main()
