import unittest

import numpy as np

from structural_geology import (
    fault_displacement,
    fold_surface,
    saturated_aquifer_mask,
    stratigraphic_unit_index,
    structural_horizon,
)


class StructuralGeologyTests(unittest.TestCase):
    def test_fold_train_is_periodic_across_strike_and_warped_along_strike(self):
        across = np.linspace(-2000, 2000, 401)
        zero = np.zeros_like(across)
        profile = fold_surface(
            zero, across, amplitude_m=120, wavelength_m=1000,
            warp_amplitude_m=0,
        )
        np.testing.assert_allclose(profile[:301], profile[100:], atol=1e-8)
        warped_a = fold_surface(
            np.array([0.0, 1250.0]), np.array([250.0, 250.0]),
            amplitude_m=120, wavelength_m=1000,
            warp_amplitude_m=100, warp_wavelength_m=2500,
        )
        self.assertGreater(abs(float(warped_a[0] - warped_a[1])), 1.0)

    def test_finite_fault_has_expected_throw_and_tapers_at_tips(self):
        x = np.array([0.0, 0.0, -1000.0, 1000.0])
        z = np.array([-100.0, 100.0, 0.0, 0.0])
        displacement = fault_displacement(
            x, z, throw_m=80, strike_azimuth_rad=0,
            half_length_m=1000, tip_length_m=200, damage_width_m=5,
        )
        self.assertAlmostEqual(float(displacement[0]), 0.0, delta=1e-6)
        self.assertAlmostEqual(float(displacement[1]), 80.0, delta=1e-6)
        self.assertAlmostEqual(float(displacement[2]), 0.0, delta=1e-6)
        self.assertAlmostEqual(float(displacement[3]), 0.0, delta=1e-6)

    def test_structural_horizon_composes_dip_fold_and_fault(self):
        x = np.array([0.0, 100.0])
        z = np.array([0.0, 0.0])
        horizon = structural_horizon(
            x, z, reference_elevation_m=500,
            dip_x_m_per_m=0.1, fold_amplitude_m=0,
            fault_throw_m=0,
        )
        np.testing.assert_allclose(horizon, [500.0, 510.0])

    def test_stratigraphic_boundaries_and_out_of_column_values(self):
        y = np.array([100.0, 90.0, 60.0, 10.0, 101.0])
        index = stratigraphic_unit_index(
            y, 100.0, [10.0, 20.0, 30.0]
        )
        np.testing.assert_array_equal(index, [0, 1, 2, -1, -1])

    def test_aquifer_mask_requires_permeable_unit_and_saturation(self):
        units = np.array([0, 1, 2, -1, 2])
        y = np.array([40.0, 40.0, 60.0, 40.0, 20.0])
        water = np.full(5, 50.0)
        result = saturated_aquifer_mask(
            units, y, water, [1e-4, 1e-8, 1e-3],
            minimum_conductivity_m_per_s=1e-6,
        )
        np.testing.assert_array_equal(result, [True, False, False, False, True])

    def test_invalid_thickness_and_fault_geometry_are_rejected(self):
        with self.assertRaises(ValueError):
            stratigraphic_unit_index(50, 100, [10, 0, 20])
        with self.assertRaises(ValueError):
            fault_displacement(
                np.array([0]), np.array([0]), throw_m=10,
                strike_azimuth_rad=0, half_length_m=100,
                tip_length_m=200,
            )


if __name__ == "__main__":
    unittest.main()
