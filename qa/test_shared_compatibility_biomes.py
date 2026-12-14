#!/usr/bin/env python3
"""Data-pack/codec and pure-Java compatibility policy smoke tests."""
import json, pathlib, subprocess, tempfile, unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
RES=ROOT/"neoforge/src/main/resources"
JAVA=ROOT/"neoforge/src/main/java/org/realscale/neoforge"
TEST=ROOT/"neoforge/src/test/java/org/realscale/neoforge"
DATA=RES/"data/realscale"
def read(p):return json.loads(p.read_text())
class SharedCompatibilityTests(unittest.TestCase):
    def test_both_public_presets_share_policy_and_no_sky_islands(self):
        worlds=[read(DATA/"worldgen/world_preset"/(n+".json"))["dimensions"] for n in
            ("natural_automate_three_realms","extended_terrain")]
        srcs=[w["minecraft:overworld"]["generator"]["biome_source"] for w in worlds]
        for s in srcs:
            self.assertEqual(s["type"],"realscale:compatibility")
            self.assertEqual((s["external_chance"],s["realscale_chance"],s["patch_quarts"]),(40,30,128))
            self.assertNotIn("sky_ocean",json.dumps(s))
            for name in ("deep_dark","river","frozen_river","mushroom_fields","beach"):
                self.assertNotIn(name,s["fallback_biomes"])
        self.assertEqual(srcs[0]["fallback_biomes"],srcs[1]["fallback_biomes"])
        self.assertEqual([s["sea_level"] for s in srcs],[63,-1905])
        for realm in ("minecraft:the_nether","minecraft:the_end"):
            self.assertEqual(worlds[0][realm],worlds[1][realm])
    def test_optional_candidate_tags_and_native_delegate(self):
        s=read(DATA/"worldgen/world_preset/extended_terrain.json")["dimensions"]["minecraft:overworld"]["generator"]["biome_source"]
        tags=set(s["fallback_biomes"].values());self.assertGreaterEqual(len(tags),16)
        mods=set()
        for tag in tags:
            self.assertTrue(tag.startswith("#realscale:compat/"))
            content=read(DATA/"tags/worldgen/biome"/(tag.split(":")[1]+".json"))
            self.assertFalse(content["replace"])
            for item in content["values"]:
                self.assertFalse(item["required"])
                if not item["id"].startswith("#"):mods.add(item["id"].split(":")[0])
        self.assertTrue({"biomesoplenty","biomeswevegone","regions_unexplored","terralith","realscale"}<=mods)
        java=(JAVA/"CompatibilityBiomeSource.java").read_text()
        self.assertIn("BiomeSource.CODEC.fieldOf",java)
        self.assertIn('Codec.intRange(0,100).optionalFieldOf("external_chance",65)',java)
        self.assertIn('Codec.intRange(0,100).optionalFieldOf("realscale_chance",5)',java)
        self.assertIn("BiomeCompatibilityMath.validWeights",java)
        self.assertIn("Biome.LIST_CODEC",java)
        self.assertIn("source.possibleBiomes().stream()",java)
        self.assertIn("source.getNoiseBiome(x,y,z,sampler)",java)
        self.assertIn('!key.get().location().getNamespace().equals("minecraft"))return original',java)
        self.assertIn("candidate.is(BiomeTags.IS_DEEP_OCEAN)",java)
        self.assertIn("BiomeTags.IS_OVERWORLD",java)
        self.assertIn("CompatibilityBiomeSource.CODEC",(JAVA/"RealScaleMod.java").read_text())
        self.assertIn("local_surface_only",(JAVA/"NaturalEcotoneBiomeSource.java").read_text())
    def test_math(self):
        with tempfile.TemporaryDirectory() as d:
            subprocess.run(["javac","-d",d,str(JAVA/"BiomeCompatibilityMath.java"),str(TEST/"BiomeCompatibilityMathSmoke.java")],check=True)
            subprocess.run(["java","-cp",d,"org.realscale.neoforge.BiomeCompatibilityMathSmoke"],check=True)
if __name__=="__main__":unittest.main()
