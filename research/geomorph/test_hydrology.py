import unittest

import numpy as np

from hydrology import (
    accumulate_d8,
    analyze_hydrology,
    build_d8_graph,
    priority_flood_fill,
)


class HydrologyNetworkTests(unittest.TestCase):
    def test_priority_flood_fills_closed_depression_to_spill_level(self):
        dem = np.full((7, 7), 100.0)
        dem[1:6, 1:6] = 80.0
        dem[0, 3] = 80.0
        dem[3, 3] = 20.0
        filled, valid, rank, parent = priority_flood_fill(dem)
        self.assertTrue(np.all(valid))
        self.assertEqual(filled[3, 3], 80.0)
        self.assertEqual(filled[2, 2], 80.0)
        self.assertGreaterEqual(rank[3, 3], 0)
        self.assertEqual(parent.shape, dem.shape)

    def test_d8_graph_is_acyclic_and_accumulation_conserves_area(self):
        rows, cols = 12, 17
        x = np.arange(cols, dtype=float)[None, :]
        dem = np.broadcast_to(100.0 - x, (rows, cols)).copy()
        filled, valid, rank, parent = priority_flood_fill(dem)
        downstream, direction, slope = build_d8_graph(
            filled, valid, rank, parent, 2.0, 3.0
        )
        for row, col in zip(*np.nonzero(valid)):
            target = int(downstream[row, col])
            if target >= 0:
                tr, tc = divmod(target, cols)
                self.assertLess(rank[tr, tc], rank[row, col])
        counts, area, order = accumulate_d8(downstream, valid, 6.0)
        outlet_area = float(np.sum(area[valid & (downstream < 0)]))
        self.assertAlmostEqual(outlet_area, rows * cols * 6.0)
        self.assertGreaterEqual(int(np.max(order)), 1)
        self.assertTrue(np.all(np.isfinite(counts)))
        self.assertTrue(np.all(np.isfinite(slope)))
        self.assertTrue(np.all(direction[valid] >= -1))

    def test_nodata_hole_is_a_boundary_and_never_receives_flow(self):
        dem = np.full((9, 9), 10.0)
        dem[4, 4] = np.nan
        dem[3, 3] = 0.0
        result = analyze_hydrology(dem, 1.0, 1.0, 3.0)
        self.assertFalse(result["valid_mask"][4, 4])
        self.assertTrue(np.isnan(result["pit_fill_depth_m"][4, 4]))
        self.assertEqual(result["flow_accumulation_cells"][4, 4], 0.0)
        self.assertEqual(result["strahler_order"][4, 4], 0)
        for target in result["downstream_flat_index"][result["valid_mask"]]:
            if target >= 0:
                self.assertTrue(result["valid_mask"].ravel()[target])

    def test_flat_grid_is_deterministic_and_routes_without_cycles(self):
        dem = np.full((15, 15), 42.0)
        first = analyze_hydrology(dem, 1.0, 1.0, 5.0)
        second = analyze_hydrology(dem, 1.0, 1.0, 5.0)
        np.testing.assert_array_equal(
            first["downstream_flat_index"], second["downstream_flat_index"]
        )
        np.testing.assert_array_equal(
            first["flow_accumulation_cells"], second["flow_accumulation_cells"]
        )
        self.assertAlmostEqual(
            first["diagnostics"]["total_contributing_area_m2"], 225.0
        )

    def test_channel_threshold_uses_contributing_area_not_biomes(self):
        dem = np.tile(np.arange(20, dtype=float)[::-1], (20, 1))
        low = analyze_hydrology(dem, 2.0, 2.0, 8.0)
        high = analyze_hydrology(dem, 2.0, 2.0, 80.0)
        self.assertGreaterEqual(
            np.count_nonzero(low["channel_mask"]),
            np.count_nonzero(high["channel_mask"]),
        )
        self.assertGreater(np.max(low["contributing_area_m2"]), 8.0)

    def test_rejects_invalid_dimensions_and_cell_spacing(self):
        with self.assertRaises(ValueError):
            priority_flood_fill(np.ones((2, 4)))
        filled, valid, rank, parent = priority_flood_fill(np.ones((3, 3)))
        with self.assertRaises(ValueError):
            build_d8_graph(filled, valid, rank, parent, 0.0, 1.0)


if __name__ == "__main__":
    unittest.main()
