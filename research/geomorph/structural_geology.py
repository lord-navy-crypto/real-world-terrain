#!/usr/bin/env python3
"""Metric structural-geology fields for offline GeoMorph research.

The module models geometric horizons, fold trains, finite fault offsets,
stratigraphic unit assignment and a simple saturated-permeability mask.
It deliberately does not place Minecraft blocks or register biomes.
"""
from __future__ import annotations

import math
import numpy as np


def _coordinates(x_m, z_m):
    x, z = np.broadcast_arrays(
        np.asarray(x_m, dtype=np.float64),
        np.asarray(z_m, dtype=np.float64),
    )
    if not np.isfinite(x).all() or not np.isfinite(z).all():
        raise ValueError("coordinates must be finite")
    return x, z


def _finite(name, value):
    if not math.isfinite(float(value)):
        raise ValueError(f"{name} must be finite")


def _positive(name, value):
    _finite(name, value)
    if float(value) <= 0:
        raise ValueError(f"{name} must be positive")


def _smoothstep01(value):
    t = np.clip(value, 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def fold_surface(
    x_m,
    z_m,
    *,
    amplitude_m,
    wavelength_m,
    axis_azimuth_rad=0.0,
    phase_rad=0.0,
    warp_amplitude_m=0.0,
    warp_wavelength_m=5000.0,
    harmonic_asymmetry=0.0,
    center_x_m=0.0,
    center_z_m=0.0,
):
    """Return an oriented fold train with optional axial warp/asymmetry.

    The fold axis is the along-strike direction. The periodic cross-strike
    component is a geometric template, not a tectonic stress solver.
    """
    _positive("amplitude_m", amplitude_m)
    _positive("wavelength_m", wavelength_m)
    _positive("warp_wavelength_m", warp_wavelength_m)
    for name, value in (
        ("axis_azimuth_rad", axis_azimuth_rad),
        ("phase_rad", phase_rad),
        ("warp_amplitude_m", warp_amplitude_m),
        ("harmonic_asymmetry", harmonic_asymmetry),
        ("center_x_m", center_x_m),
        ("center_z_m", center_z_m),
    ):
        _finite(name, value)
    if not -0.45 <= harmonic_asymmetry <= 0.45:
        raise ValueError("harmonic asymmetry must be in [-0.45, 0.45]")
    x, z = _coordinates(x_m, z_m)
    dx, dz = x - center_x_m, z - center_z_m
    cosine, sine = math.cos(axis_azimuth_rad), math.sin(axis_azimuth_rad)
    along = dx * cosine + dz * sine
    across = -dx * sine + dz * cosine
    warped = across + warp_amplitude_m * np.sin(
        2.0 * math.pi * along / warp_wavelength_m
    )
    phase = 2.0 * math.pi * warped / wavelength_m + phase_rad
    return amplitude_m * (
        np.cos(phase) + harmonic_asymmetry * np.cos(2.0 * phase)
    )


def fault_displacement(
    x_m,
    z_m,
    *,
    throw_m,
    strike_azimuth_rad,
    trace_x_m=0.0,
    trace_z_m=0.0,
    half_length_m=10000.0,
    damage_width_m=20.0,
    tip_length_m=200.0,
):
    """Return a finite fault's smoothly tapered vertical throw field.

    The throw transitions across the damage zone and tapers to zero at both
    fault tips. Positive and negative throw conventions are preserved.
    """
    _finite("throw_m", throw_m)
    _positive("half_length_m", half_length_m)
    _positive("damage_width_m", damage_width_m)
    _positive("tip_length_m", tip_length_m)
    for name, value in (
        ("strike_azimuth_rad", strike_azimuth_rad),
        ("trace_x_m", trace_x_m),
        ("trace_z_m", trace_z_m),
    ):
        _finite(name, value)
    if tip_length_m > half_length_m:
        raise ValueError("tip length cannot exceed fault half-length")
    x, z = _coordinates(x_m, z_m)
    dx, dz = x - trace_x_m, z - trace_z_m
    cosine, sine = math.cos(strike_azimuth_rad), math.sin(strike_azimuth_rad)
    along = dx * cosine + dz * sine
    across = -dx * sine + dz * cosine
    left_tip = _smoothstep01((along + half_length_m) / tip_length_m)
    right_tip = _smoothstep01((half_length_m - along) / tip_length_m)
    finite_trace = left_tip * right_tip
    across_fault = 0.5 * (1.0 + np.tanh(across / damage_width_m))
    return throw_m * finite_trace * across_fault


def structural_horizon(
    x_m,
    z_m,
    *,
    reference_elevation_m,
    dip_x_m_per_m=0.0,
    dip_z_m_per_m=0.0,
    fold_amplitude_m=0.0,
    fold_wavelength_m=4000.0,
    fold_axis_azimuth_rad=0.0,
    fold_phase_rad=0.0,
    fold_warp_amplitude_m=0.0,
    fold_warp_wavelength_m=5000.0,
    fold_asymmetry=0.0,
    fault_throw_m=0.0,
    fault_strike_azimuth_rad=0.0,
    fault_half_length_m=10000.0,
    fault_damage_width_m=20.0,
    fault_tip_length_m=200.0,
    origin_x_m=0.0,
    origin_z_m=0.0,
):
    """Compose regional dip, folded horizons and an optional fault offset."""
    for name, value in (
        ("reference_elevation_m", reference_elevation_m),
        ("dip_x_m_per_m", dip_x_m_per_m),
        ("dip_z_m_per_m", dip_z_m_per_m),
        ("origin_x_m", origin_x_m),
        ("origin_z_m", origin_z_m),
    ):
        _finite(name, value)
    x, z = _coordinates(x_m, z_m)
    horizon = (
        reference_elevation_m
        + dip_x_m_per_m * (x - origin_x_m)
        + dip_z_m_per_m * (z - origin_z_m)
    )
    if fold_amplitude_m != 0:
        horizon = horizon + fold_surface(
            x, z,
            amplitude_m=abs(fold_amplitude_m),
            wavelength_m=fold_wavelength_m,
            axis_azimuth_rad=fold_axis_azimuth_rad,
            phase_rad=fold_phase_rad,
            warp_amplitude_m=fold_warp_amplitude_m,
            warp_wavelength_m=fold_warp_wavelength_m,
            harmonic_asymmetry=fold_asymmetry,
            center_x_m=origin_x_m,
            center_z_m=origin_z_m,
        ) * (1.0 if fold_amplitude_m > 0 else -1.0)
    if fault_throw_m != 0:
        horizon = horizon + fault_displacement(
            x, z,
            throw_m=fault_throw_m,
            strike_azimuth_rad=fault_strike_azimuth_rad,
            trace_x_m=origin_x_m,
            trace_z_m=origin_z_m,
            half_length_m=fault_half_length_m,
            damage_width_m=fault_damage_width_m,
            tip_length_m=fault_tip_length_m,
        )
    return horizon


def stratigraphic_unit_index(y_m, horizon_elevation_m, layer_thicknesses_m):
    """Map depth below a structural horizon to a zero-based layer index.

    Values above the top horizon and below the modeled stratigraphic column
    return -1. Boundaries are deterministic: a depth exactly equal to a
    layer thickness belongs to the next deeper layer.
    """
    thicknesses = np.asarray(layer_thicknesses_m, dtype=np.float64)
    if thicknesses.ndim != 1 or thicknesses.size == 0:
        raise ValueError("layer thicknesses must be a non-empty 1-D sequence")
    if not np.isfinite(thicknesses).all() or np.any(thicknesses <= 0):
        raise ValueError("layer thicknesses must be finite and positive")
    y, horizon = np.broadcast_arrays(
        np.asarray(y_m, dtype=np.float64),
        np.asarray(horizon_elevation_m, dtype=np.float64),
    )
    if not np.isfinite(y).all() or not np.isfinite(horizon).all():
        raise ValueError("elevations must be finite")
    depth = horizon - y
    cumulative = np.cumsum(thicknesses)
    indices = np.searchsorted(cumulative, depth, side="right").astype(np.int32)
    outside = (depth < 0.0) | (depth >= cumulative[-1])
    indices = np.where(outside, -1, indices).astype(np.int32)
    return int(indices) if indices.ndim == 0 else indices


def saturated_aquifer_mask(
    unit_index,
    y_m,
    water_table_elevation_m,
    hydraulic_conductivity_m_per_s,
    *,
    minimum_conductivity_m_per_s=1e-6,
):
    """Identify permeable modeled units below a supplied water table.

    This is a lithology/permeability mask, not a groundwater-flow solver.
    The conductivity array is indexed by stratigraphic unit.
    """
    conductivity = np.asarray(hydraulic_conductivity_m_per_s, dtype=np.float64)
    if conductivity.ndim != 1 or conductivity.size == 0:
        raise ValueError("conductivity values must be a non-empty 1-D sequence")
    if not np.isfinite(conductivity).all() or np.any(conductivity < 0):
        raise ValueError("conductivity values must be finite and nonnegative")
    _positive("minimum_conductivity_m_per_s", minimum_conductivity_m_per_s)
    raw_units = np.asarray(unit_index)
    if not np.issubdtype(raw_units.dtype, np.integer):
        if not np.isfinite(raw_units).all() or not np.equal(raw_units, np.floor(raw_units)).all():
            raise ValueError("unit indices must be finite integers")
    units, y, water = np.broadcast_arrays(
        raw_units.astype(np.int64),
        np.asarray(y_m, dtype=np.float64),
        np.asarray(water_table_elevation_m, dtype=np.float64),
    )
    if not np.isfinite(y).all() or not np.isfinite(water).all():
        raise ValueError("water and sample elevations must be finite")
    in_column = (units >= 0) & (units < conductivity.size)
    safe_units = np.clip(units, 0, conductivity.size - 1)
    permeable = conductivity[safe_units] >= minimum_conductivity_m_per_s
    result = in_column & permeable & (y <= water)
    return bool(result) if result.ndim == 0 else result
