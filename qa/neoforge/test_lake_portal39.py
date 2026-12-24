import copy
import unittest
from rcon_worldgen_smoke import verified_fixed_portal_obstruction

class PortalEvidenceTest(unittest.TestCase):
    def fixture(self):
        return {"x":23296,"y":-1652,"z":-82176,
            "saved_blocks":{**{str(y):"minecraft:water" for y in range(-1656,-1652)},"-1652":"minecraft:netherrack"},
            "structure_references":{"minecraft:ruined_portal":[-22058952030800]},
            "nearby_structure_starts":[{"id":"minecraft:ruined_portal","chunk":[1456,-5136],
                "pieces":[{"id":"minecraft:rupo","BB":[23296,-1651,-82176,23304,-1645,-82168]}]}],
            "nearby_portal_blocks":{"minecraft:obsidian":12,"minecraft:netherrack":572},
            "same_stage_water":341}
    def test_real_evidence(self):
        self.assertTrue(verified_fixed_portal_obstruction(self.fixture()))
    def test_no_blanket_waiver(self):
        for key,val in (("x",23297),("structure_references",{}),("nearby_structure_starts",[]),
                        ("same_stage_water",0),("nearby_portal_blocks",{}),("saved_blocks",{})):
            d=self.fixture();d[key]=val
            self.assertFalse(verified_fixed_portal_obstruction(d),key)
    def test_wrong_reference_or_box(self):
        d=self.fixture();d["structure_references"]["minecraft:ruined_portal"]=[0]
        self.assertFalse(verified_fixed_portal_obstruction(d))
        d=self.fixture();d["nearby_structure_starts"][0]["pieces"][0]["BB"][0]+=1
        self.assertFalse(verified_fixed_portal_obstruction(d))
if __name__=="__main__":unittest.main()
