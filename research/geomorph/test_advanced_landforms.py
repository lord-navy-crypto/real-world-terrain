import unittest

import numpy as np

from advanced_landforms import (
    alluvial_fan_surface,
    coastal_terrace_profile,
    karst_doline_surface,
    volcanic_edifice_surface,
    yardang_ridge_field,
)


class AdvancedLandformTests(unittest.TestCase):
    def test_volcanic_edifice_has_crater_and_raised_rim(self):
        radius = np.array([0.0, 180.0, 260.0, 1200.0])
        surface = volcanic_edifice_surface(
            radius, np.zeros_like(radius),
            edifice_height_m=900, radius_m=1200,
            crater_radius_m=180, crater_depth_m=220,
            rim_height_m=90, rim_width_m=55,
        )
        self.assertLess(surface[0], surface[1])
        self.assertGreater(surface[2], surface[3])
        self.assertAlmostEqual(float(surface[3]), 0.0, delta=1.0)

    def test_karst_doline_has_bowl_and_annular_rim(self):
        radius = np.array([0.0, 450.0, 900.0, 2700.0])
        surface = karst_doline_surface(
            radius, np.zeros_like(radius),
            sink_depth_m=65, radius_m=900,
            rim_height_m=18, rim_width_m=75,
        )
        self.assertLess(surface[0], surface[1])
        self.assertGreater(surface[2], surface[1])
        self.assertAlmostEqual(float(surface[3]), 0.0, delta=0.1)

    def test_alluvial_fan_spreads_and_distributary_channels_cut_the_surface(self):
        x = np.array([100.0, 500.0, 500.0, 500.0])
        z = np.array([0.0, 0.0, 100.0, 900.0])
        surface = alluvial_fan_surface(
            x, z, fan_length_m=1500, half_angle_rad=0.6,
            apex_thickness_m=80, distributary_depth_m=12,
            channel_width_m=35, channel_count=5,
        )
        self.assertGreater(surface[0], surface[1])
        self.assertLess(surface[1], surface[2])
        self.assertAlmostEqual(float(surface[3]), 0.0, delta=0.1)

    def test_fan_toe_is_continuous(self):
        x = np.array([1499.99, 1500., 1500.01])
        out = alluvial_fan_surface(x, np.zeros_like(x), fan_length_m=1500,
            half_angle_rad=0.6, apex_thickness_m=80, distributary_depth_m=12,
            channel_width_m=35, channel_count=5)
        self.assertLess(np.max(np.abs(out)), 1e-5)

    def test_coastal_terrace_contains_two_risers_and_wave_notch(self):
        distance = np.linspace(-100, 1500, 1601)
        profile = coastal_terrace_profile(
            distance,
            cliff_height_m=45, cliff_position_m=300, cliff_width_m=20,
            upper_terrace_height_m=35, upper_cliff_position_m=1000,
            upper_cliff_width_m=25, wave_notch_depth_m=8,
            wave_notch_position_m=280, wave_notch_width_m=12,
            inland_gradient=0.002,
        )
        near_notch = np.argmin(np.abs(distance - 280))
        adjacent = np.argmin(np.abs(distance - 260))
        upper = np.argmin(np.abs(distance - 1100))
        middle = np.argmin(np.abs(distance - 700))
        self.assertLess(profile[near_notch], profile[adjacent])
        self.assertGreater(profile[upper], profile[middle] + 25.0)

    def test_yardang_ridges_are_crosswind_periodic_and_longitudinally_modulated(self):
        cross = np.linspace(-1000, 1000, 401)
        x = np.zeros_like(cross)
        profile = yardang_ridge_field(
            x, cross, ridge_amplitude_m=30,
            ridge_spacing_m=400, ridge_width_m=45,
            longitudinal_modulation=0,
        )
        np.testing.assert_allclose(profile[:321], profile[80:], atol=1e-8)
        along = np.array([0.0, 1500.0])
        across = np.array([100.0, 100.0])
        modulated = yardang_ridge_field(
            along, across, ridge_amplitude_m=30,
            ridge_spacing_m=400, ridge_width_m=45,
            longitudinal_modulation=0.35,
            longitudinal_wavelength_m=3000,
        )
        self.assertGreater(abs(float(modulated[0] - modulated[1])), 0.1)

    def test_rejects_invalid_physical_parameters(self):
        with self.assertRaises(ValueError):
            volcanic_edifice_surface(
                np.array([0.0]), np.array([0.0]),
                edifice_height_m=100, radius_m=100,
                crater_radius_m=100, crater_depth_m=20,
                rim_height_m=10, rim_width_m=5,
            )
        with self.assertRaises(ValueError):
            alluvial_fan_surface(
                np.array([0.0]), np.array([0.0]),
                fan_length_m=100, half_angle_rad=0.5,
                apex_thickness_m=10, distributary_depth_m=2,
                channel_width_m=5, channel_count=0,
            )


if __name__ == "__main__":
    unittest.main()
