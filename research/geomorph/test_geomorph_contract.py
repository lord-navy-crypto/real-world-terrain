import copy
import json
import tempfile
import unittest
from pathlib import Path
from geomorph_contract import load_catalog, metric_bounds, plan_candidates, region_key
from generate_java_profiles import validate_dimension_contract

class GeoMorphContractTest(unittest.TestCase):
    def test_catalog(self):
        c = load_catalog()
        self.assertEqual(len(c["profiles"]), 72)
        self.assertTrue(all("prototype_parameters" in p for p in c["profiles"]))
        self.assertEqual(len({p["group"] for p in c["profiles"]}), 12)
        self.assertEqual(list(dict.fromkeys(p["group"] for p in c["profiles"])),
            ["mountain","plateau_basin","fluvial_erosion","fluvial_deposition",
             "glacial_erosion","glacial_deposition","volcanic","karst","aeolian","arid","coastal","wetland_cold"])
        self.assertTrue(all(0 < p["prototype_parameters"]["micro_amplitude_m"] <= 8
            and 4 <= p["prototype_parameters"]["micro_wavelength_m"] <= 32 for p in c["profiles"]))
        self.assertEqual(sum("legacy_calibration" in p for p in c["profiles"]), 6)

    def test_dimension_and_density_sampling_contract(self):
        catalog=load_catalog()
        validate_dimension_contract(catalog)
        root=Path(__file__).resolve().parents[2]
        noise=json.loads((root/"neoforge/src/main/resources/data/realscale/worldgen/noise_settings/georeal_ultimate.json").read_text())
        self.assertEqual(4 * noise["noise"]["size_horizontal"],4)
        self.assertEqual(4 * noise["noise"]["size_vertical"],4)
        self.assertEqual((4 * noise["noise"]["size_horizontal"]),(4 * noise["noise"]["size_vertical"]))
        dimension=json.loads((root/"neoforge/src/main/resources/data/realscale/dimension_type/georeal_ultimate_overworld.json").read_text())
        self.assertEqual(dimension["height"],2096)
        self.assertEqual(dimension["min_y"],-64)
        self.assertEqual(noise["sea_level"],63)
        preview_noise=json.loads((root/"neoforge/src/main/resources/data/realscale/worldgen/noise_settings/georeal_ultimate_geomorph_preview.json").read_text())
        preview_preset=json.loads((root/"neoforge/src/main/resources/data/realscale/worldgen/world_preset/georeal_ultimate_geomorph_preview.json").read_text())
        self.assertEqual(preview_noise["noise"],noise["noise"])
        self.assertEqual(preview_noise["sea_level"],63)
        self.assertEqual(preview_preset["dimensions"]["minecraft:overworld"]["generator"]["settings"],"realscale:georeal_ultimate_geomorph_preview")
        signal=json.loads((root/"neoforge/src/main/resources/data/realscale/worldgen/density_function/georeal_ultimate_geomorph_preview/height_signal.json").read_text())
        self.assertEqual(signal["type"],"realscale:geomorph_metric")
        preliminary=json.loads((root/"neoforge/src/main/resources/data/realscale/worldgen/density_function/georeal_ultimate_geomorph_preview/preliminary_density.json").read_text())
        self.assertEqual(preliminary["type"],"realscale:geomorph_preliminary")
        self.assertEqual(preliminary["height_signal"],"realscale:georeal_ultimate_geomorph_preview/height_signal")
        gradient=json.loads((root/"neoforge/src/main/resources/data/realscale/worldgen/density_function/georeal_ultimate/terrain_density.json").read_text())["argument2"]
        self.assertEqual(gradient["from_y"],-64)
        self.assertEqual(gradient["to_y"],2032)
        self.assertAlmostEqual(gradient["from_value"],(63-(-64))/128)
        self.assertAlmostEqual(gradient["to_value"],(63-2032)/128)

    def test_metric(self):
        self.assertEqual(metric_bounds(0, 100, datum_offset_m=63), (63, 163))
        self.assertEqual(metric_bounds(-20, 200, datum_offset_m=100), (80, 300))
        self.assertEqual(metric_bounds(-64, 2031), (-64, 2031))
        for args in [(0, 8849), (-65, 0), (float("nan"), 0), (10, 0)]:
            with self.assertRaises(ValueError):
                metric_bounds(*args)
        with self.assertRaises(ValueError):
            metric_bounds(0, 1, datum_offset_m=0.5)
        with self.assertRaises(ValueError):
            metric_bounds(0, 8849, datum_offset_m=63)

    def test_regional_budget_and_determinism(self):
        ids = [p["id"] for p in load_catalog()["profiles"]]
        a = plan_candidates(42, -1, -1, ids)
        self.assertEqual(len(a), 3)
        self.assertEqual(a, plan_candidates(42, -4096, -4096, reversed(ids)))
        self.assertEqual(region_key(-1,-4097), (-1,-2))
        self.assertEqual(plan_candidates(1,0,0,[]), ())
        self.assertEqual(plan_candidates(1,0,0,["a","a"]), ("a",))
        with self.assertRaises(ValueError):
            plan_candidates(1,0,0,ids,4)

    def test_reject_compression_and_duplicate(self):
        for change in ("scale","duplicate"):
            c = copy.deepcopy(load_catalog())
            if change == "scale":
                c["scale"]["meters_per_block"]["y"] = 2
            else:
                c["profiles"].append(c["profiles"][0])
            with tempfile.TemporaryDirectory() as d:
                p = Path(d)/"catalog.json"
                p.write_text(json.dumps(c))
                with self.assertRaises(ValueError):
                    load_catalog(p)

if __name__ == "__main__":
    unittest.main()
