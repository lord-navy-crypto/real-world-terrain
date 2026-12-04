import tempfile
import unittest
from pathlib import Path

import numpy as np
import rasterio
from rasterio.transform import from_origin

from acquire_copdem_target import (
    largest_valid_rectangle,
    load_target,
    tile_bounds,
    tile_name,
    tile_url,
    utm_epsg_for,
    project_crop_to_utm,
)


class CopernicusAcquisitionTests(unittest.TestCase):
    def test_glo90_tile_url_uses_official_resolution_token_and_key_shape(self):
        name = "Copernicus_DSM_COG_30_N27_00_E086_00_DEM"
        self.assertEqual(tile_name("N27_00_E086_00"), name)
        self.assertEqual(
            tile_url("N27_00_E086_00"),
            "https://copernicus-dem-90m.s3.amazonaws.com/"
            + name + "/" + name + ".tif",
        )

    def test_tile_bounds_handle_all_hemispheres(self):
        self.assertEqual(tile_bounds("N27_00_E086_00"), (86.0, 27.0, 87.0, 28.0))
        self.assertEqual(tile_bounds("N36_00_W113_00"), (-113.0, 36.0, -112.0, 37.0))
        self.assertEqual(tile_bounds("S25_00_E015_00"), (15.0, -25.0, 16.0, -24.0))

    def test_all_declared_study_windows_fit_inside_their_copernicus_tiles(self):
        for target_id in (
            "everest_himalaya",
            "grand_canyon",
            "yosemite_glacial_valley",
            "hawaii_volcanic",
            "guilin_karst",
            "namib_dunes",
        ):
            with self.subTest(target=target_id):
                target = load_target(target_id)
                west, south, east, north = tile_bounds(target["tile"])
                window = target["study_window_degrees"]
                self.assertGreaterEqual(window["west"], west)
                self.assertGreaterEqual(window["south"], south)
                self.assertLessEqual(window["east"], east)
                self.assertLessEqual(window["north"], north)

    def test_utm_zone_and_hemisphere_are_deterministic(self):
        self.assertEqual(utm_epsg_for(86.7, 27.7), 32645)
        self.assertEqual(utm_epsg_for(-119.5, 37.5), 32611)
        self.assertEqual(utm_epsg_for(15.5, -24.5), 32733)

    def test_largest_valid_rectangle_excludes_nodata_corners(self):
        mask = np.ones((6, 7), dtype=bool)
        mask[0, 0] = False
        mask[0, 6] = False
        mask[5, 0:2] = False
        rectangle = largest_valid_rectangle(mask)
        row0, col0, row1, col1 = rectangle
        self.assertTrue(np.all(mask[row0:row1, col0:col1]))
        self.assertGreaterEqual((row1 - row0) * (col1 - col0), 20)

    def test_metric_projection_trims_nodata_and_writes_a_valid_projected_grid(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            source_path = root / "source.tif"
            output_path = root / "projected.tif"
            values = np.arange(128 * 128, dtype=np.float32).reshape(128, 128)
            values[20:25, 20:25] = -9999.0
            with rasterio.open(
                source_path, "w", driver="GTiff", width=128, height=128,
                count=1, dtype="float32", crs="EPSG:4326",
                transform=from_origin(86.0, 28.0, 0.001, 0.001),
                nodata=-9999.0,
            ) as dataset:
                dataset.write(values, 1)

            target = {
                "tile": "N27_00_E086_00",
                "study_window_degrees": {
                    "west": 86.02, "south": 27.88,
                    "east": 86.12, "north": 27.98,
                },
            }
            processing = project_crop_to_utm(source_path, target, output_path)
            with rasterio.open(output_path) as projected:
                data = projected.read(1, masked=True)
                self.assertTrue(projected.crs.is_projected)
                self.assertEqual(projected.crs.to_epsg(), 32645)
                self.assertIsNone(projected.nodata)
                self.assertGreaterEqual(projected.width, 32)
                self.assertGreaterEqual(projected.height, 32)
                self.assertFalse(np.ma.getmaskarray(data).any())
                self.assertTrue(np.isfinite(data).all())
            self.assertEqual(processing["horizontal_crs"], "EPSG:32645")
            self.assertEqual(processing["resampling"], "bilinear")

    def test_rejects_malformed_tiles_and_out_of_utm_latitudes(self):
        with self.assertRaises(ValueError):
            tile_name("N27_E086")
        with self.assertRaises(ValueError):
            utm_epsg_for(0, 89)


if __name__ == "__main__":
    unittest.main()
