import unittest

import numpy as np

from fit_process_kernels import fit_process_kernel
from process_kernels import (
    dune_train_surface,
    fluvial_valley_surface,
    glacial_u_valley_surface,
)


class ProcessKernelTests(unittest.TestCase):
    def test_fluvial_valley_has_a_low_thalweg_and_meandering_planform(self):
        cross = np.linspace(-500, 500, 101)
        straight = fluvial_valley_surface(
            np.zeros_like(cross), cross, depth_m=120, width_m=80,
            meander_amplitude_m=0,
        )
        along = np.linspace(-500, 500, 101)
        straight_axis = fluvial_valley_surface(
            along, np.zeros_like(along), depth_m=120, width_m=80,
            meander_amplitude_m=0,
        )
        meandering = fluvial_valley_surface(
            along, np.zeros_like(along), depth_m=120, width_m=80,
            meander_amplitude_m=60, meander_wavelength_m=700,
        )
        self.assertAlmostEqual(float(straight[50]), 0.0, places=6)
        self.assertGreater(float(straight[0]), 100.0)
        self.assertGreater(float(np.max(np.abs(meandering - straight_axis))), 5.0)

    def test_glacial_u_valley_has_a_finite_flat_floor_and_monotonic_walls(self):
        across = np.linspace(-400, 400, 801)
        x = np.zeros_like(across)
        z = across
        profile = glacial_u_valley_surface(
            x, z, depth_m=300, wall_width_m=180, floor_half_width_m=35
        )
        self.assertTrue(np.allclose(profile[np.abs(across) <= 35], 0.0))
        right = profile[across >= 35]
        self.assertTrue(np.all(np.diff(right) >= -1e-10))
        self.assertAlmostEqual(float(np.max(profile)), 300.0)

    def test_dune_train_has_a_sharper_lee_face_than_stoss_slope(self):
        x = np.linspace(0, 100, 10001)
        z = np.zeros_like(x)
        profile = dune_train_surface(
            x, z, amplitude_m=20, wavelength_m=100, stoss_fraction=0.8
        )
        stoss_slope = (profile[8000] - profile[0]) / 80.0
        lee_slope = (profile[-1] - profile[8000]) / 20.0
        self.assertGreater(abs(lee_slope), abs(stoss_slope) * 2.5)

    def test_fluvial_fit_recovers_synthetic_depth_and_width(self):
        rows, cols = 72, 88
        dx, dz = 10.0, 10.0
        row, col = np.indices((rows, cols))
        x = (col - (cols - 1) / 2) * dx
        z = (row - (rows - 1) / 2) * dz
        expected = (
            230.0 + 0.012 * x - 0.008 * z
            + fluvial_valley_surface(
                x, z, depth_m=140.0, width_m=95.0,
                meander_amplitude_m=18.0, meander_wavelength_m=1200.0,
            )
        )
        fitted = fit_process_kernel(
            "v_valley", expected, dx, dz,
            meander_wavelength_m=1200.0,
        )
        self.assertEqual(fitted["status"], "candidate_fit_not_validated")
        self.assertLess(fitted["metrics"]["rmse_m"], 0.5)
        self.assertAlmostEqual(fitted["parameters"]["relief_depth_m"], 140.0, delta=2.0)
        self.assertAlmostEqual(fitted["parameters"]["cross_valley_width_m"], 95.0, delta=5.0)

    def test_glacial_fit_recovers_synthetic_floor_and_wall_shape(self):
        rows, cols = 72, 88
        dx, dz = 10.0, 10.0
        row, col = np.indices((rows, cols))
        x = (col - (cols - 1) / 2) * dx
        z = (row - (rows - 1) / 2) * dz
        expected = (
            410.0 + 0.004 * x + 0.006 * z
            + glacial_u_valley_surface(
                x, z, depth_m=210.0, wall_width_m=150.0,
                floor_half_width_m=55.0,
            )
        )
        fitted = fit_process_kernel("u_valley", expected, dx, dz)
        self.assertLess(fitted["metrics"]["rmse_m"], 0.5)
        self.assertAlmostEqual(fitted["parameters"]["relief_depth_m"], 210.0, delta=2.0)
        self.assertAlmostEqual(fitted["parameters"]["cross_valley_width_m"], 150.0, delta=5.0)
        self.assertAlmostEqual(
            fitted["parameters"]["meander_amplitude_or_floor_half_width_m"],
            55.0, delta=5.0,
        )

    def test_fit_rejects_unknown_profile_and_insufficient_samples(self):
        with self.assertRaises(ValueError):
            fit_process_kernel("fold_mountains", np.ones((16, 16)), 1, 1)
        with self.assertRaises(ValueError):
            fit_process_kernel("u_valley", np.full((16, 16), np.nan), 1, 1)


if __name__ == "__main__":
    unittest.main()
