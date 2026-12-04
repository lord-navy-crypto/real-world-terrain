import unittest

from geomorph_contract import load_catalog, metric_bounds, plan_candidates, region_key


class GeoMorphResearchContractTest(unittest.TestCase):
    def test_catalog_has_72_unfitted_candidates_in_12_process_groups(self):
        catalog = load_catalog()
        self.assertEqual(len(catalog["profiles"]), 72)
        self.assertEqual(len({profile["group"] for profile in catalog["profiles"]}), 12)
        self.assertTrue(all(profile["status"] == "candidate_unfitted" for profile in catalog["profiles"]))
        self.assertTrue(all(
            profile["prototype_parameters"]["provenance"] == "authored_placeholder_not_dem_fit"
            for profile in catalog["profiles"]
        ))
        self.assertEqual(catalog["scale"]["meters_per_block"], {"x": 1, "y": 1, "z": 1})
        self.assertFalse(catalog["scale"]["vertical_compression"])

    def test_metric_bounds_reject_clamping_compression_and_datum_guessing(self):
        self.assertEqual(metric_bounds(0, 100, datum_offset_m=63), (63, 163))
        self.assertEqual(metric_bounds(-20, 200, datum_offset_m=100), (80, 300))
        self.assertEqual(metric_bounds(-64, 2031), (-64, 2031))
        for low, high in ((0, 8849), (-65, 0), (float("nan"), 0), (10, 0)):
            with self.assertRaises(ValueError):
                metric_bounds(low, high)
        with self.assertRaises(ValueError):
            metric_bounds(0, 1, datum_offset_m=0.5)
        with self.assertRaises(ValueError):
            metric_bounds(0, 8849, datum_offset_m=63)

    def test_regional_shortlist_is_deterministic_and_bounded(self):
        ids = [profile["id"] for profile in load_catalog()["profiles"]]
        selected = plan_candidates(42, -1, -1, ids)
        self.assertEqual(len(selected), 3)
        self.assertEqual(selected, plan_candidates(42, -4096, -4096, reversed(ids)))
        self.assertEqual(region_key(-1, -4097), (-1, -2))
        self.assertEqual(plan_candidates(1, 0, 0, []), ())
        self.assertEqual(plan_candidates(1, 0, 0, ["a", "a"]), ("a",))
        with self.assertRaises(ValueError):
            plan_candidates(1, 0, 0, ids, 4)


if __name__ == "__main__":
    unittest.main()
