#!/usr/bin/env python3
"""Resource and pure-Java regression checks for the independent 4064-block preset."""
import json, pathlib, unittest, subprocess, tempfile
ROOT=pathlib.Path(__file__).resolve().parents[1]
RES=ROOT/"neoforge/src/main/resources"
DATA=RES/"data/realscale"
WORLD=DATA/"worldgen"
JAVA=ROOT/"neoforge/src/main/java/org/realscale/neoforge"
TEST=ROOT/"neoforge/src/test/java/org/realscale/neoforge"
def read(p): return json.loads(p.read_text())

class ExtendedTerrainTest(unittest.TestCase):
    def test_vertical_bounds_and_bedrock(self):
        d=read(DATA/"dimension_type/extended_terrain_overworld.json")
        self.assertEqual((d["min_y"],d["height"],d["logical_height"]),(-2032,4064,4064))
        self.assertEqual(d["min_y"]+d["height"]-1,2031)
        n=read(WORLD/"noise_settings/extended_terrain.json")
        self.assertEqual((n["noise"]["min_y"],n["noise"]["height"],n["sea_level"]),(-2032,4064,-1905))
        self.assertEqual(n["surface_rule"]["sequence"][0]["if_true"]["true_at_and_below"],{"above_bottom":0})
        self.assertEqual(n["surface_rule"]["sequence"][-1]["then_run"]["result_state"]["Name"],"minecraft:deepslate")
    def test_surface_mapping_and_legacy_graphs(self):
        path=WORLD/"density_function"
        a=read(path/"natural_automate/terrain_density.json")
        b=read(path/"extended_terrain/terrain_density.json")
        def at(g,y):
            return g["from_value"]+(g["to_value"]-g["from_value"])*(y-g["from_y"])/(g["to_y"]-g["from_y"])
        def eval_height(node,h):
            if isinstance(node,(int,float)): return node
            if isinstance(node,str):
                self.assertEqual(node,a["argument1"]); return h
            x,y=(eval_height(node[k],h) for k in ("argument1","argument2"))
            return {"minecraft:min":min(x,y),"minecraft:max":max(x,y),
                "minecraft:add":x+y,"minecraft:mul":x*y}[node["type"]]
        for y in (-64,0,63,1000,2031):
            self.assertAlmostEqual(at(a["argument2"],y),at(b["argument2"],y-1968))
        for y in (-2032,-1905,-500,2032):
            self.assertAlmostEqual(at(b["argument2"],y),(-1905-y)/128)
        for h in (-1,0,1,2,4,10,15,40):
            self.assertAlmostEqual(eval_height(b["argument1"],h)*128,
                min(3872,h*128+1.1*max(0,h*128-256)))
        self.assertEqual(read(DATA/"dimension_type/realism_max_overworld.json")["min_y"],-64)
        n=read(WORLD/"noise_settings/extended_terrain.json")
        self.assertEqual(n["noise_router"]["depth"],"realscale:extended_terrain/terrain_density")
        self.assertEqual(n["noise_router"]["initial_density_without_jaggedness"],"realscale:extended_terrain/preliminary_density")
        self.assertEqual(n["noise_router"]["final_density"]["type"],"realscale:extended_terrain_caverns")
        self.assertNotIn("upper_caves",n["noise_router"]["final_density"])
        temp=n["noise_router"]["temperature"]["adjusted"]
        self.assertEqual(temp["sea_level"],-1905)
        self.assertEqual(temp["base"]["base"]["argument2"]["argument2"]["from_y"],-1872)
        mix=read(RES/"realscale.extended_terrain.mixins.json")
        self.assertIn("ExtendedTerrainAbsoluteAnchorMixin",mix["mixins"])
        anchor=(JAVA/"mixin/ExtendedTerrainAbsoluteAnchorMixin.java").read_text()
        self.assertIn("realscale$isExtendedTerrain()",anchor)
        self.assertIn("translateLegacyY(cir.getReturnValue())",anchor)
    def test_preserve_sources_structures_and_old_preset(self):
        legacy=read(WORLD/"world_preset/natural_automate_three_realms.json")["dimensions"]
        new=read(WORLD/"world_preset/extended_terrain.json")["dimensions"]
        src=new["minecraft:overworld"]["generator"]["biome_source"]
        self.assertEqual(src["type"],"realscale:compatibility")
        self.assertEqual(src["source"],{"type":"minecraft:multi_noise","preset":"minecraft:overworld"})
        self.assertEqual(new["minecraft:overworld"]["type"],"realscale:extended_terrain_overworld")
        for dim in ("minecraft:the_nether","minecraft:the_end"): self.assertEqual(legacy[dim],new[dim])
        for tag in ("normal","extended"):
            self.assertEqual(read(RES/f"data/minecraft/tags/worldgen/world_preset/{tag}.json")["values"],
                ["realscale:natural_automate_three_realms","realscale:extended_terrain","realscale:geomorph_72_three_realms","realscale:geomorph_72_extended"])
        for feature,step in (("extended_ore_compat","underground_ores"),("extended_cave_habitats","underground_decoration")):
            mod=read(DATA/f"neoforge/biome_modifier/{feature}.json")
            self.assertEqual((mod["type"],mod["biomes"],mod["step"]),("neoforge:add_features","#minecraft:is_overworld",step))
            self.assertEqual(read(WORLD/f"placed_feature/{feature}.json")["feature"],"realscale:"+feature)
        code=(JAVA/"ExtendedTerrainFeature.java").read_text()
        self.assertIn("if (!TVAWorldGuard.hasExtendedTerrain(context)) return false",code)
        self.assertIn("Registries.CONFIGURED_FEATURE",code)
        for tag in ("extended_shallow_ores","extended_deep_ores","extended_mountain_ores"):
            self.assertEqual(read(DATA/f"tags/worldgen/configured_feature/{tag}.json"),{"replace":False,"values":[]})
        self.assertIn("getRandomElementOf(tag,c.random())",code)
        self.assertIn("Heightmap.Types.OCEAN_FLOOR_WG",code)
        self.assertIn("if (TVAWorldGuard.hasExtendedTerrain(context)) return false",(JAVA/"SkyIslandFeature.java").read_text())
    def test_vertical_ecology_hooks_and_paired_relief(self):
        import importlib.util
        spec=importlib.util.spec_from_file_location("paired_relief",ROOT/"qa/neoforge/audit_paired_relief.py")
        m=importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
        # Minecraft heightmaps store min-relative first-free block in non-crossing 64-bit slots.
        for base,height,sea in ((-64,2096,63),(-2032,4064,-1905)):
            v=sea+1-base; bits=height.bit_length(); per=64//bits
            data=[sum(v<<(j*bits) for j in range(per))]*((256+per-1)//per)
            self.assertEqual(m.unpack_heightmap(data,base,height,sea),[0]*256)
        r=m.compare({(0,0):[0,256,1000]}, {(0,0):[0,256,1818]})
        self.assertEqual(r["lowland_abs_delta_mean"],0)
        self.assertEqual(r["highland_delta_mean"],818)
        mix=read(RES/"realscale.extended_terrain.mixins.json")
        for name in ("ExtendedLevelEcologyMixin","ExtendedBiomeClimateMixin","ExtendedServerWeatherMixin","ExtendedSlimeSpawnMixin","ExtendedInitialMobBiomeMixin"):
            self.assertIn(name,mix["mixins"])
            self.assertTrue((JAVA/"mixin"/(name+".java")).is_file())
        self.assertIn("ExtendedClientWeatherMixin",mix["client"])
        api=(JAVA/"VerticalEcology.java").read_text()
        self.assertIn("dimensionTypeRegistration().unwrapKey()",api)
        self.assertIn("ExtendedVerticalMath.legacyY(physicalPos.getY())",api)
        self.assertIn("require=3,expect=3",(JAVA/"mixin/ExtendedSlimeSpawnMixin.java").read_text())
    def test_sky_hotpath(self):
        d=read(WORLD/"density_function/extended_terrain/preliminary_density.json")
        self.assertEqual(d,{"type":"realscale:extended_preliminary_density","height_signal":"realscale:natural_automate/height_signal"})
        mix=read(RES/"realscale.extended_terrain.mixins.json")
        self.assertIn("ExtendedPreliminarySurfaceMixin",mix["mixins"])
        self.assertIn("ExtendedSkyAquiferMixin",mix["mixins"])
        self.assertIn("globalFluidPicker instanceof ExtendedFluidPicker",(JAVA/"mixin/ExtendedSkyAquiferMixin.java").read_text())
        self.assertIn("initialDensityNoJaggedness instanceof ExtendedPreliminaryDensity",(JAVA/"mixin/ExtendedPreliminarySurfaceMixin.java").read_text())
        with tempfile.TemporaryDirectory() as dest:
            subprocess.run(["javac","-d",dest,str(JAVA/"ExtendedVerticalMath.java"),str(JAVA/"ExtendedSkyMath.java"),str(TEST/"ExtendedSkyMathSmoke.java")],check=True)
            subprocess.run(["java","-cp",dest,"org.realscale.neoforge.ExtendedSkyMathSmoke"],check=True)
    def test_cell_air_material_proof(self):
        mix=read(RES/"realscale.extended.skycells.mixins.json")
        self.assertIn("ExtendedSkyCellMixin",mix["mixins"])
        self.assertIn("ExtendedCellDensityAccessor",mix["mixins"])
        with tempfile.TemporaryDirectory() as dest:
            subprocess.run(["javac","-d",dest,str(JAVA/"ExtendedVerticalMath.java"),
                            str(JAVA/"ExtendedSkyMath.java"),str(JAVA/"ExtendedSkyCellMath.java"),
                            str(TEST/"ExtendedSkyCellMathSmoke.java")],check=True)
            subprocess.run(["java","-cp",dest,"org.realscale.neoforge.ExtendedSkyCellMathSmoke"],check=True)
    def test_coordinate_math(self):
        with tempfile.TemporaryDirectory() as dest:
            subprocess.run(["javac","-d",dest,str(JAVA/"ExtendedVerticalMath.java"),str(TEST/"ExtendedVerticalMathSmoke.java")],check=True)
            subprocess.run(["java","-cp",dest,"org.realscale.neoforge.ExtendedVerticalMathSmoke"],check=True)
if __name__=="__main__": unittest.main()
