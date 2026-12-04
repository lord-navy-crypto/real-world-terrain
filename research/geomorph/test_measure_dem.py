import tempfile
import unittest
from pathlib import Path

import numpy as np
import rasterio
from rasterio.transform import from_origin

from measure_dem import statistics, measure, sha256_file


class MetricDemTest(unittest.TestCase):
    def test_slope_and_curvature_in_metric_units(self):
        h = np.tile(np.arange(64, dtype=float) * 2, (64, 1))
        stats = statistics(h, 2, 2)
        self.assertAlmostEqual(stats["slope_deg"]["p50"], 45)
        self.assertAlmostEqual(stats["laplacian_per_m"]["p50"], 0)
        self.assertAlmostEqual(stats["plan_curvature_per_m"]["p50"], 0)
        self.assertAlmostEqual(stats["profile_curvature_per_m"]["p50"], 0)
        self.assertEqual(stats["native_spacing_m"], [2, 2])
        self.assertNotIn("100", stats["residual_rms_m_by_smoothing_m"])
        self.assertIn("10", stats["topographic_position_index_by_scale_m"])
        self.assertIn("30", stats["local_relief_m_by_scale_m"])
        self.assertIn("1", stats["tri_rms_m_by_neighbor_offset_cells"])

    def test_flat_surface_has_zero_tpi_relief_and_tri(self):
        stats = statistics(np.zeros((128, 128), dtype=float), 1, 1)
        for scale in stats["topographic_position_index_by_scale_m"]:
            tpi = stats["topographic_position_index_by_scale_m"][scale]
            self.assertAlmostEqual(tpi["raw_tpi_m"]["p50"], 0)
            self.assertAlmostEqual(tpi["standardized_tpi"]["p50"], 0)
            self.assertGreater(tpi["landform_position_fraction"]["flat"], 0.99)
        for values in stats["local_relief_m_by_scale_m"].values():
            self.assertAlmostEqual(values["p95"], 0)
        for values in stats["tri_rms_m_by_neighbor_offset_cells"].values():
            self.assertAlmostEqual(values["p95"], 0)

    def test_multiscale_tpi_distinguishes_a_ridge_and_a_valley(self):
        x = np.arange(128, dtype=float) - 64
        ridge = np.tile(-np.abs(x), (128, 1))
        valley = np.tile(np.abs(x), (128, 1))
        ridge_stats = statistics(ridge, 1, 1)
        valley_stats = statistics(valley, 1, 1)
        ridge_fraction = ridge_stats["topographic_position_index_by_scale_m"]["10"]["landform_position_fraction"]["ridge_peak"]
        valley_fraction = valley_stats["topographic_position_index_by_scale_m"]["10"]["landform_position_fraction"]["valley"]
        self.assertGreater(ridge_fraction, 0)
        self.assertGreater(valley_fraction, 0)

    def test_reject_invalid_data(self):
        with self.assertRaises(ValueError):
            statistics(np.ones((32, 32)) * np.nan, 1, 1)
        with self.assertRaises(ValueError):
            statistics(np.ones((32, 32)), 0, 1)

    def test_projected_raster_and_provenance(self):
        with tempfile.TemporaryDirectory() as directory:
            dem = Path(directory) / "sample.tif"
            heights = np.tile(np.arange(32, dtype=np.float32), (32, 1))
            with rasterio.open(
                dem, "w", driver="GTiff", height=32, width=32, count=1,
                dtype="float32", crs="EPSG:32611",
                transform=from_origin(500000, 4000000, 1, 1),
            ) as dst:
                dst.write(heights, 1)
            metadata = {
                "dataset": "synthetic test fixture",
                "source_url": "test fixture",
                "license_url": "test fixture",
                "vertical_datum": "test sea datum",
                "sample_id": "fixture",
                "source_sha256": sha256_file(dem),
                "split": "holdout",
                "surface_type": "DTM",
                "elevation_unit": "meter",
                "sea_relative_confirmed": True,
                "vertical_datum_normalized_to_msl": True,
                "vertical_datum_offset_m": 0,
                "vertical_datum_conversion_source": "documented synthetic MSL fixture",
            }
            result = measure("u_valley", dem, metadata)
            self.assertEqual(result["schema"], "realscale:geomorph_sample/v2")
            self.assertEqual(
                result["strict_sea_relative_height_eligibility"],
                {
                    "eligible": True, "min_y": 63, "max_y": 94,
                    "vertical_datum_offset_m": 0,
                    "conversion_source": "documented synthetic MSL fixture",
                },
            )
            self.assertEqual(result["status"], "measured_statistics_not_runtime_fit")
            self.assertEqual(
                result["spatial"]["native_bounds_m"],
                [500000.0, 3999968.0, 500032.0, 4000000.0],
            )
            self.assertEqual(result["spatial"]["area_m2"], 1024.0)
            self.assertEqual(result["spatial"]["detail_limit_m"], 1.0)
            self.assertTrue(result["native_resolution_eligibility"]["one_meter_or_finer"])
            self.assertIn("topographic_position_index_by_scale_m", result["stats"])
            self.assertIn("plan_curvature_per_m", result["stats"])
            metadata["sea_relative_confirmed"] = False
            self.assertFalse(measure("u_valley", dem, metadata)["strict_sea_relative_height_eligibility"]["eligible"])
            metadata["sea_relative_confirmed"] = True
            metadata["vertical_datum_conversion_source"] = ""
            self.assertFalse(measure("u_valley", dem, metadata)["strict_sea_relative_height_eligibility"]["eligible"])
            metadata["vertical_datum_conversion_source"] = "documented synthetic MSL fixture"
            metadata["source_sha256"] = "wrong"
            with self.assertRaises(ValueError):
                measure("u_valley", dem, metadata)


if __name__ == "__main__":
    unittest.main()
