#!/usr/bin/env python3
"""Fit selected GeoMorph process-kernel parameters to one training DEM.

This is a calibration aid, not a certification step. Orientation and the
fluvial meander wavelength are supplied by the researcher; the fit estimates
vertical datum, broad plane, relief amplitude, cross-valley width and one
process-specific shape parameter. Holdout rasters must remain untouched.
"""
from __future__ import annotations

import math
import numpy as np
from scipy.optimize import least_squares

from process_kernels import fluvial_valley_surface, glacial_u_valley_surface


SUPPORTED_PROFILES = {"v_valley", "fluvial_v_valley", "u_valley"}


def fit_process_kernel(
    profile_id,
    dem_m,
    dx_m,
    dz_m,
    *,
    axis_azimuth_rad=0.0,
    meander_wavelength_m=5000.0,
    max_samples=12000,
):
    if profile_id not in SUPPORTED_PROFILES:
        raise ValueError(f"unsupported process-kernel profile: {profile_id}")
    if not (math.isfinite(dx_m) and math.isfinite(dz_m) and dx_m > 0 and dz_m > 0):
        raise ValueError("DEM spacing must be finite positive meters")
    if not math.isfinite(axis_azimuth_rad):
        raise ValueError("axis azimuth must be finite")
    if not math.isfinite(meander_wavelength_m) or meander_wavelength_m <= 0:
        raise ValueError("meander wavelength must be finite and positive")
    if not isinstance(max_samples, int) or max_samples < 50:
        raise ValueError("max_samples must be an integer >= 50")

    dem = np.asarray(dem_m, dtype=np.float64)
    if dem.ndim != 2 or min(dem.shape) < 8:
        raise ValueError("DEM must be a 2-D grid at least 8x8")
    valid = np.isfinite(dem)
    if np.count_nonzero(valid) < 50:
        raise ValueError("at least 50 finite DEM cells are required")

    rows, cols = dem.shape
    stride = max(1, int(math.ceil(math.sqrt(np.count_nonzero(valid) / max_samples))))
    sampled = dem[::stride, ::stride]
    sampled_valid = np.isfinite(sampled)
    row_idx, col_idx = np.indices(sampled.shape)
    x = (col_idx[sampled_valid] * stride - (cols - 1) / 2.0) * dx_m
    z = (row_idx[sampled_valid] * stride - (rows - 1) / 2.0) * dz_m
    target = sampled[sampled_valid]
    if target.size < 50:
        raise ValueError("sampling left fewer than 50 finite DEM cells")

    p05, p50, p95 = np.percentile(target, [5, 50, 95])
    relief = max(float(p95 - p05), 1e-3)
    max_extent = max(rows * dz_m, cols * dx_m)
    min_width = 2.0 * min(dx_m, dz_m)
    max_width = max(min_width * 1.01, max_extent * 0.45)
    max_secondary = max(min_width, max_extent * 0.25)

    # theta = datum, x-slope, z-slope, depth, width, meander/floor width
    initial = np.array([
        float(p05),
        0.0,
        0.0,
        relief,
        min(max_extent / 8.0, max_width * 0.8),
        min(max_extent / 32.0, max_secondary * 0.8),
    ], dtype=np.float64)
    lower = np.array([-np.inf, -0.5, -0.5, 0.0, min_width, 0.0])
    upper = np.array([np.inf, 0.5, 0.5, relief * 5.0, max_width, max_secondary])
    initial = np.minimum(np.maximum(initial, lower + np.array([0, 0, 0, 1e-9, 1e-9, 0])), upper - np.array([0, 0, 0, 1e-9, 1e-9, 1e-9]))
    scale = max(relief, 1.0)

    def predict(theta):
        offset, slope_x, slope_z, depth, width, secondary = theta
        if profile_id in {"v_valley", "fluvial_v_valley"}:
            shape = fluvial_valley_surface(
                x, z,
                depth_m=depth,
                width_m=width,
                axis_azimuth_rad=axis_azimuth_rad,
                meander_amplitude_m=secondary,
                meander_wavelength_m=meander_wavelength_m,
            )
        else:
            shape = glacial_u_valley_surface(
                x, z,
                depth_m=depth,
                wall_width_m=width,
                floor_half_width_m=secondary,
                axis_azimuth_rad=axis_azimuth_rad,
            )
        return offset + slope_x * x + slope_z * z + shape

    def residual(theta):
        return (predict(theta) - target) / scale

    result = least_squares(
        residual,
        initial,
        bounds=(lower, upper),
        method="trf",
        loss="soft_l1",
        f_scale=0.05,
        x_scale="jac",
        max_nfev=500,
    )
    fitted = predict(result.x)
    errors = fitted - target
    rmse = float(np.sqrt(np.mean(errors * errors)))
    mae = float(np.mean(np.abs(errors)))
    total = float(np.sum((target - np.mean(target)) ** 2))
    r_squared = 1.0 - float(np.sum(errors * errors)) / total if total > 0 else None
    names = (
        "vertical_datum_m",
        "regional_slope_x_m_per_m",
        "regional_slope_z_m_per_m",
        "relief_depth_m",
        "cross_valley_width_m",
        "meander_amplitude_or_floor_half_width_m",
    )
    return {
        "schema": "realscale:geomorph_kernel_fit/v1",
        "profile_id": profile_id,
        "status": "candidate_fit_not_validated",
        "fit_scope": "single training raster; no holdout evidence or runtime certification",
        "kernel": "fluvial_valley_surface" if profile_id in {"v_valley", "fluvial_v_valley"} else "glacial_u_valley_surface",
        "axis_azimuth_rad_fixed": float(axis_azimuth_rad),
        "meander_wavelength_m_fixed": float(meander_wavelength_m) if profile_id in {"v_valley", "fluvial_v_valley"} else None,
        "native_spacing_m": [float(dx_m), float(dz_m)],
        "sample_count": int(target.size),
        "sampling_stride": int(stride),
        "optimizer": {
            "success": bool(result.success),
            "status": int(result.status),
            "message": str(result.message),
            "function_evaluations": int(result.nfev),
        },
        "parameters": {
            name: float(value) for name, value in zip(names, result.x)
        },
        "metrics": {
            "rmse_m": rmse,
            "mae_m": mae,
            "absolute_error_p95_m": float(np.percentile(np.abs(errors), 95)),
            "r_squared": r_squared,
        },
        "warning": (
            "A low training-raster residual does not establish process realism. "
            "Check independent holdout landforms, spatial autocorrelation, edge "
            "continuity, geology and hydrology before promoting any coefficients."
        ),
    }
