import json
import tempfile
import unittest
from pathlib import Path

from aggregate_samples import aggregate


def sample(index, split, bounds):
    return {
        "schema": "realscale:geomorph_sample/v2",
        "metric_version": "multiscale_tpi_curvature_relief_tri_v1",
        "profile_id": "u_valley",
        "source": {
            "sample_id": f"s{index}",
            "source_sha256": f"{index:064x}",
            "split": split,
            "surface_type": "DTM",
            "crs": "EPSG:32611",
        },
        "spatial": {
            "native_bounds_m": bounds,
            "geographic_bounds_deg": [
                -120 + index * .01, 35, -119.99 + index * .01, 35.01
            ],
            "detail_limit_m": 1,
        },
        "strict_sea_relative_height_eligibility": {"eligible": True},
        "stats": {
            "relief_p95_p05_m": 100 + index,
            "slope_deg": {"p50": 10, "p95": 30},
            "abs_laplacian_per_m": {"p95": .01},
            "abs_plan_curvature_per_m": {"p95": .02},
            "abs_profile_curvature_per_m": {"p95": .03},
            "residual_rms_m_by_smoothing_m": {"10": 2.0, "30": 4.0},
            "topographic_position_index_by_scale_m": {
                "10": {
                    "standardized_tpi": {"p05": -1.2, "p50": 0.0, "p95": 1.3},
                    "landform_position_fraction": {
                        "ridge_peak": .1, "upper_slope": .15, "midslope": .3,
                        "lower_slope": .15, "valley": .1, "flat": .2,
                    },
                }
            },
            "local_relief_m_by_scale_m": {
                "10": {"p50": 12.0, "p95": 24.0}
            },
            "tri_rms_m_by_neighbor_offset_cells": {
                "1": {"p50": 1.2, "p95": 2.4}
            },
            "semivariograms": {
                "1": {"x_m2": 1.0, "z_m2": .8},
                "2": {"x_m2": 2.0, "z_m2": 1.5},
            },
        },
    }


class AggregateSamplesTest(unittest.TestCase):
    def write(self, directory, rows):
        paths = []
        for index, row in enumerate(rows):
            path = Path(directory) / f"{index}.json"
            path.write_text(json.dumps(row), encoding="utf-8")
            paths.append(str(path))
        return paths

    def test_independent_train_holdout_and_joint_multiscale_features(self):
        with tempfile.TemporaryDirectory() as directory:
            rows = [
                sample(1, "train", [0, 0, 10, 10]),
                sample(2, "train", [20, 0, 30, 10]),
                sample(3, "train", [40, 0, 50, 10]),
                sample(4, "holdout", [60, 0, 70, 10]),
                sample(5, "holdout", [80, 0, 90, 10]),
            ]
            result = aggregate("u_valley", self.write(directory, rows))
            self.assertEqual(result["schema"], "realscale:geomorph_evidence/v3")
            self.assertEqual(result["sample_counts"], {"train": 3, "holdout": 2})
            self.assertTrue(result["native_resolution_m"]["all_samples_1m_or_finer"])
            self.assertIn("roughness_rms_10m", result["features"])
            self.assertIn("tpi_z_p95_10m", result["features"])
            self.assertIn("landform_fraction_valley_10m", result["features"])
            self.assertIn("local_relief_p95_10m", result["features"])
            self.assertIn("tri_rms_p95_offset_1_cells", result["features"])
            self.assertIn("semivariogram_log_anisotropy_lag_1", result["features"])
            self.assertEqual(len(result["train"][0]["vector"]), len(result["features"]))
            self.assertEqual(result["scale_support"]["tpi_m"], ["10"])

    def test_float_roundoff_at_touching_geographic_edges_is_not_overlap(self):
        with tempfile.TemporaryDirectory() as directory:
            rows = [
                sample(1, "train", [0, 0, 10, 10]),
                sample(2, "train", [20, 0, 30, 10]),
                sample(3, "train", [40, 0, 50, 10]),
                sample(4, "holdout", [60, 0, 70, 10]),
                sample(5, "holdout", [80, 0, 90, 10]),
            ]
            result = aggregate("u_valley", self.write(directory, rows))
            self.assertTrue(result["spatial_independence"]["checked"])

    def test_reject_overlapping_training_samples(self):
        with tempfile.TemporaryDirectory() as directory:
            rows = [
                sample(1, "train", [0, 0, 10, 10]),
                sample(2, "train", [5, 5, 15, 15]),
                sample(3, "train", [40, 0, 50, 10]),
                sample(4, "holdout", [60, 0, 70, 10]),
                sample(5, "holdout", [80, 0, 90, 10]),
            ]
            with self.assertRaisesRegex(ValueError, "overlap"):
                aggregate("u_valley", self.write(directory, rows))

    def test_reject_duplicate_hash(self):
        with tempfile.TemporaryDirectory() as directory:
            rows = [
                sample(1, "train", [0, 0, 10, 10]),
                sample(2, "train", [20, 0, 30, 10]),
                sample(3, "train", [40, 0, 50, 10]),
                sample(4, "holdout", [60, 0, 70, 10]),
                sample(5, "holdout", [80, 0, 90, 10]),
            ]
            rows[1]["source"]["source_sha256"] = rows[0]["source"]["source_sha256"]
            with self.assertRaisesRegex(ValueError, "duplicate"):
                aggregate("u_valley", self.write(directory, rows))


if __name__ == "__main__":
    unittest.main()
