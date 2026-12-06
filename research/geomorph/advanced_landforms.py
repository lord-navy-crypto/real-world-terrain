#!/usr/bin/env python3
"""Additional process-shaped landform kernels for GeoMorph research.

All coordinates and dimensions are metric. These are deterministic geometric
templates, not full landscape-evolution or material-transport solvers.
"""
from __future__ import annotations

import math
import numpy as np


def _finite(name, value):
    if not math.isfinite(float(value)):
        raise ValueError(f"{name} must be finite")


def _positive(name, value):
    _finite(name, value)
    if float(value) <= 0:
        raise ValueError(f"{name} must be positive")


def _coords(x_m, z_m):
    x, z = np.broadcast_arrays(
        np.asarray(x_m, dtype=np.float64),
        np.asarray(z_m, dtype=np.float64),
    )
    if not np.isfinite(x).all() or not np.isfinite(z).all():
        raise ValueError("coordinates must be finite")
    return x, z


def _oriented(x, z, axis_azimuth_rad, center_x_m, center_z_m):
    _finite("axis_azimuth_rad", axis_azimuth_rad)
    _finite("center_x_m", center_x_m)
    _finite("center_z_m", center_z_m)
    dx, dz = x - center_x_m, z - center_z_m
    c, s = math.cos(axis_azimuth_rad), math.sin(axis_azimuth_rad)
    return dx * c + dz * s, -dx * s + dz * c


def _smoothstep(value):
    t = np.clip(value, 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def volcanic_edifice_surface(
    x_m,
    z_m,
    *,
    edifice_height_m,
    radius_m,
    crater_radius_m,
    crater_depth_m,
    rim_height_m,
    rim_width_m,
    axis_azimuth_rad=0.0,
    eccentricity=1.0,
    center_x_m=0.0,
    center_z_m=0.0,
):
    """Return a cone/shield edifice with a crater depression and raised rim."""
    for name, value in (
        ("edifice_height_m", edifice_height_m),
        ("radius_m", radius_m),
        ("crater_radius_m", crater_radius_m),
        ("crater_depth_m", crater_depth_m),
        ("rim_height_m", rim_height_m),
        ("rim_width_m", rim_width_m),
    ):
        _positive(name, value)
    _positive("eccentricity", eccentricity)
    if crater_radius_m >= radius_m:
        raise ValueError("crater radius must be smaller than edifice radius")
    x, z = _coords(x_m, z_m)
    along, across = _oriented(
        x, z, axis_azimuth_rad, center_x_m, center_z_m
    )
    radial = np.sqrt(
        (along / radius_m) ** 2
        + (across / (radius_m * eccentricity)) ** 2
    )
    cone = edifice_height_m * np.power(np.maximum(1.0 - radial, 0.0), 1.15)
    crater_r = crater_radius_m / radius_m
    crater_sigma = max(crater_r * 0.55, 1e-6)
    crater = crater_depth_m * np.exp(
        -0.5 * np.power(radial / crater_sigma, 4.0)
    )
    rim_sigma = rim_width_m / radius_m
    rim = rim_height_m * np.exp(
        -0.5 * np.square((radial - crater_r) / rim_sigma)
    )
    return cone - crater + rim


def karst_doline_surface(
    x_m,
    z_m,
    *,
    sink_depth_m,
    radius_m,
    rim_height_m,
    rim_width_m,
    axis_azimuth_rad=0.0,
    eccentricity=1.0,
    center_x_m=0.0,
    center_z_m=0.0,
):
    """Return an enclosed karst doline with a bowl and dissolution rim."""
    for name, value in (
        ("sink_depth_m", sink_depth_m),
        ("radius_m", radius_m),
        ("rim_height_m", rim_height_m),
        ("rim_width_m", rim_width_m),
    ):
        _positive(name, value)
    _positive("eccentricity", eccentricity)
    x, z = _coords(x_m, z_m)
    along, across = _oriented(
        x, z, axis_azimuth_rad, center_x_m, center_z_m
    )
    radial = np.sqrt(
        (along / radius_m) ** 2
        + (across / (radius_m * eccentricity)) ** 2
    )
    bowl = -sink_depth_m * np.exp(-0.5 * np.square(radial / 0.58))
    rim = rim_height_m * np.exp(
        -0.5 * np.square((radial - 0.92) / (rim_width_m / radius_m))
    )
    return bowl + rim


def alluvial_fan_surface(
    x_m,
    z_m,
    *,
    fan_length_m,
    half_angle_rad,
    apex_thickness_m,
    distributary_depth_m,
    channel_width_m,
    channel_count=5,
    axis_azimuth_rad=0.0,
    center_x_m=0.0,
    center_z_m=0.0,
):
    """Return a sector-shaped alluvial fan with diverging distributary cuts."""
    for name, value in (
        ("fan_length_m", fan_length_m),
        ("apex_thickness_m", apex_thickness_m),
        ("distributary_depth_m", distributary_depth_m),
        ("channel_width_m", channel_width_m),
    ):
        _positive(name, value)
    if not math.isfinite(half_angle_rad) or not 0.05 <= half_angle_rad <= math.pi / 2:
        raise ValueError("fan half-angle must be in [0.05, pi/2]")
    if not isinstance(channel_count, int) or not 1 <= channel_count <= 15:
        raise ValueError("channel_count must be an integer in [1, 15]")
    x, z = _coords(x_m, z_m)
    along, across = _oriented(
        x, z, axis_azimuth_rad, center_x_m, center_z_m
    )
    radius = np.sqrt(along * along + across * across)
    angle = np.arctan2(across, np.maximum(along, 1e-9))
    angular_distance = np.abs(angle)
    sector = _smoothstep(
        (half_angle_rad - angular_distance) / max(half_angle_rad * 0.18, 1e-6)
    )
    radial_fraction = np.clip(radius / fan_length_m, 0.0, 1.0)
    fan_envelope = apex_thickness_m * np.square(1.0 - radial_fraction) * sector
    channels = np.zeros_like(fan_envelope)
    if channel_count == 1:
        offsets = np.array([0.0])
    else:
        offsets = np.linspace(-half_angle_rad * 0.78, half_angle_rad * 0.78, channel_count)
    for offset in offsets:
        # Each distributary diverges from the apex; cross-track distance
        # grows with radius, unlike parallel sinusoidal grooves.
        channel_center = np.tan(float(offset)) * np.maximum(along, 0.0)
        cross_track = np.abs(across - channel_center)
        groove = np.exp(-0.5 * np.square(cross_track / channel_width_m))
        channels = np.maximum(channels, groove)
    active = (along >= 0.0) & (radius <= fan_length_m) & (
        angular_distance <= half_angle_rad
    )
    toe_fade = 1.0 - _smoothstep((radial_fraction - 0.8) / 0.2)
    apex_fade = _smoothstep(radius / max(channel_width_m, 1e-6))
    incision = np.where(active, distributary_depth_m * channels * sector * toe_fade * apex_fade, 0.0)
    return np.maximum(fan_envelope - incision, -distributary_depth_m)


def coastal_terrace_profile(
    inland_distance_m,
    *,
    cliff_height_m,
    cliff_position_m,
    cliff_width_m,
    upper_terrace_height_m,
    upper_cliff_position_m,
    upper_cliff_width_m,
    wave_notch_depth_m,
    wave_notch_position_m,
    wave_notch_width_m,
    inland_gradient=0.0,
):
    """Return a cross-shore profile with a sea cliff, terrace and wave notch."""
    for name, value in (
        ("cliff_height_m", cliff_height_m),
        ("cliff_width_m", cliff_width_m),
        ("upper_terrace_height_m", upper_terrace_height_m),
        ("upper_cliff_width_m", upper_cliff_width_m),
        ("wave_notch_depth_m", wave_notch_depth_m),
        ("wave_notch_width_m", wave_notch_width_m),
    ):
        _positive(name, value)
    for name, value in (
        ("cliff_position_m", cliff_position_m),
        ("upper_cliff_position_m", upper_cliff_position_m),
        ("wave_notch_position_m", wave_notch_position_m),
        ("inland_gradient", inland_gradient),
    ):
        _finite(name, value)
    distance = np.asarray(inland_distance_m, dtype=np.float64)
    if not np.isfinite(distance).all():
        raise ValueError("inland distance must be finite")
    cliff = cliff_height_m * _smoothstep(
        (distance - cliff_position_m + cliff_width_m) / (2.0 * cliff_width_m)
    )
    upper = upper_terrace_height_m * _smoothstep(
        (distance - upper_cliff_position_m + upper_cliff_width_m)
        / (2.0 * upper_cliff_width_m)
    )
    notch = wave_notch_depth_m * np.exp(
        -0.5 * np.square((distance - wave_notch_position_m) / wave_notch_width_m)
    )
    return inland_gradient * distance + cliff + upper - notch


def yardang_ridge_field(
    x_m,
    z_m,
    *,
    ridge_amplitude_m,
    ridge_spacing_m,
    ridge_width_m,
    axis_azimuth_rad=0.0,
    longitudinal_wavelength_m=3000.0,
    longitudinal_modulation=0.0,
    phase_cycles=0.0,
    center_x_m=0.0,
    center_z_m=0.0,
):
    """Return wind-aligned yardang ridges with narrow grooves between them."""
    for name, value in (
        ("ridge_amplitude_m", ridge_amplitude_m),
        ("ridge_spacing_m", ridge_spacing_m),
        ("ridge_width_m", ridge_width_m),
        ("longitudinal_wavelength_m", longitudinal_wavelength_m),
    ):
        _positive(name, value)
    if not 0.0 <= longitudinal_modulation <= 0.4:
        raise ValueError("longitudinal modulation must be in [0, 0.4]")
    _finite("phase_cycles", phase_cycles)
    x, z = _coords(x_m, z_m)
    along, across = _oriented(
        x, z, axis_azimuth_rad, center_x_m, center_z_m
    )
    phase = np.mod(across / ridge_spacing_m + phase_cycles, 1.0)
    signed_distance = (phase - 0.5) * ridge_spacing_m
    ridge = np.exp(-0.5 * np.square(signed_distance / ridge_width_m))
    modulation = 1.0 + longitudinal_modulation * np.cos(
        2.0 * math.pi * along / longitudinal_wavelength_m
    )
    return ridge_amplitude_m * (ridge - 0.25) * modulation
