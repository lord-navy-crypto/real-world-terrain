#!/usr/bin/env python3
"""Process-shaped terrain reference kernels used by GeoMorph calibration.

These kernels describe idealized geometric responses of selected processes.
They are not full landscape-evolution simulations: tectonic history,
sediment transport, climate forcing and lithology feedback remain separate
inputs. Coordinates and dimensions are meters.
"""
from __future__ import annotations

import math
import numpy as np


def _positive_finite(name, value):
    if not math.isfinite(float(value)) or float(value) <= 0:
        raise ValueError(f"{name} must be finite and positive")


def _coordinates(x_m, z_m):
    x, z = np.broadcast_arrays(
        np.asarray(x_m, dtype=np.float64),
        np.asarray(z_m, dtype=np.float64),
    )
    if not np.isfinite(x).all() or not np.isfinite(z).all():
        raise ValueError("coordinates must be finite")
    return x, z


def _oriented_coordinates(x, z, axis_azimuth_rad, center_x_m, center_z_m):
    if not math.isfinite(axis_azimuth_rad):
        raise ValueError("axis azimuth must be finite")
    if not math.isfinite(center_x_m) or not math.isfinite(center_z_m):
        raise ValueError("kernel center must be finite")
    dx, dz = x - center_x_m, z - center_z_m
    cosine, sine = math.cos(axis_azimuth_rad), math.sin(axis_azimuth_rad)
    along = dx * cosine + dz * sine
    across = -dx * sine + dz * cosine
    return along, across


def fluvial_valley_surface(
    x_m,
    z_m,
    *,
    depth_m,
    width_m,
    axis_azimuth_rad=0.0,
    meander_amplitude_m=0.0,
    meander_wavelength_m=5000.0,
    center_x_m=0.0,
    center_z_m=0.0,
    shape_exponent=2.0,
):
    """Return relative valley relief: zero at the thalweg, depth on uplands.

    A sinusoidal centerline is a bounded planform meander descriptor; the
    cross-section is a smooth concave incision profile. River routing and
    contributing area are supplied separately by the hydrology module.
    """
    _positive_finite("depth_m", depth_m)
    _positive_finite("width_m", width_m)
    _positive_finite("meander_wavelength_m", meander_wavelength_m)
    if not math.isfinite(meander_amplitude_m) or meander_amplitude_m < 0:
        raise ValueError("meander amplitude must be finite and nonnegative")
    if not math.isfinite(shape_exponent) or not 1.0 <= shape_exponent <= 6.0:
        raise ValueError("shape exponent must be in [1, 6]")
    x, z = _coordinates(x_m, z_m)
    along, across = _oriented_coordinates(
        x, z, axis_azimuth_rad, center_x_m, center_z_m
    )
    centerline = meander_amplitude_m * np.sin(
        2.0 * math.pi * along / meander_wavelength_m
    )
    distance = np.abs(across - centerline) / width_m
    profile = 1.0 - np.exp(-0.5 * np.power(distance, shape_exponent))
    return depth_m * profile


def glacial_u_valley_surface(
    x_m,
    z_m,
    *,
    depth_m,
    wall_width_m,
    floor_half_width_m,
    axis_azimuth_rad=0.0,
    center_x_m=0.0,
    center_z_m=0.0,
):
    """Return a U-shaped glacial cross-section with a finite-width floor."""
    _positive_finite("depth_m", depth_m)
    _positive_finite("wall_width_m", wall_width_m)
    if not math.isfinite(floor_half_width_m) or floor_half_width_m < 0:
        raise ValueError("floor half-width must be finite and nonnegative")
    x, z = _coordinates(x_m, z_m)
    _, across = _oriented_coordinates(
        x, z, axis_azimuth_rad, center_x_m, center_z_m
    )
    wall_distance = np.maximum(np.abs(across) - floor_half_width_m, 0.0)
    normalized = np.minimum(wall_distance / wall_width_m, 1.0)
    return depth_m * normalized * normalized


def dune_train_surface(
    x_m,
    z_m,
    *,
    amplitude_m,
    wavelength_m,
    axis_azimuth_rad=0.0,
    phase_cycles=0.0,
    stoss_fraction=0.78,
    crosswind_wavelength_m=900.0,
    crosswind_amplitude=0.0,
    center_x_m=0.0,
    center_z_m=0.0,
):
    """Return an asymmetric transverse dune train aligned with a wind axis.

    The long stoss ramp and short lee ramp approximate a slip-face profile.
    Cross-wind modulation is optional and bounded; no biome or vegetation
    signal is involved.
    """
    _positive_finite("amplitude_m", amplitude_m)
    _positive_finite("wavelength_m", wavelength_m)
    _positive_finite("crosswind_wavelength_m", crosswind_wavelength_m)
    if not math.isfinite(stoss_fraction) or not 0.55 <= stoss_fraction <= 0.9:
        raise ValueError("stoss fraction must be in [0.55, 0.9]")
    if not math.isfinite(crosswind_amplitude) or not 0.0 <= crosswind_amplitude <= 0.35:
        raise ValueError("crosswind amplitude must be in [0, 0.35]")
    if not math.isfinite(phase_cycles):
        raise ValueError("phase must be finite")
    x, z = _coordinates(x_m, z_m)
    along, across = _oriented_coordinates(
        x, z, axis_azimuth_rad, center_x_m, center_z_m
    )
    phase = np.mod(along / wavelength_m + phase_cycles, 1.0)
    rising = phase < stoss_fraction
    profile = np.where(
        rising,
        phase / stoss_fraction,
        1.0 - (phase - stoss_fraction) / (1.0 - stoss_fraction),
    )
    modulation = 1.0 + crosswind_amplitude * np.cos(
        2.0 * math.pi * across / crosswind_wavelength_m
    )
    return amplitude_m * (profile - 0.5) * modulation
