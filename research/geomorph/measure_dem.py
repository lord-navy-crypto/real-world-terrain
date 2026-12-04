#!/usr/bin/env python3
"""Measure metric terrain signatures from provenance-checked DEM samples.

This is an offline research tool. It measures terrain; it does not infer
unobserved sub-pixel detail or fit a runtime Minecraft density kernel.
"""
from __future__ import annotations
import argparse
import hashlib
import json
from pathlib import Path

import numpy as np
from scipy.ndimage import maximum_filter, minimum_filter, uniform_filter
from rasterio.warp import transform_bounds

from geomorph_contract import load_catalog, metric_bounds


TPI_SCALES_M = (10, 30, 100, 300, 1000)
LOCAL_RELIEF_SCALES_M = (10, 30, 100, 300)
TRI_OFFSETS_CELLS = (1, 3, 9)
LANDFORM_CLASSES = (
    "ridge_peak", "upper_slope", "midslope",
    "lower_slope", "valley", "flat",
)


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _quantiles(values):
    values = np.asarray(values, dtype=np.float64)
    if values.size == 0 or not np.isfinite(values).all():
        raise ValueError("terrain metric contains no finite samples")
    return dict(zip(
        ("p05", "p25", "p50", "p75", "p95"),
        map(float, np.percentile(values, [5, 25, 50, 75, 95])),
    ))


def _valid_scale(scale_m, dx, dz, rows, cols):
    return (
        scale_m >= max(dx, dz) * 2
        and scale_m * 4 <= min(rows * dz, cols * dx)
    )


def _window_size(scale_m, dx, dz):
    """Odd square-neighborhood dimensions for a metric radius."""
    return (
        max(3, 2 * int(round(scale_m / dz)) + 1),
        max(3, 2 * int(round(scale_m / dx)) + 1),
    )


def _tpi_signature(h, slope_deg, dx, dz, scale_m):
    """Return raw/standardized TPI and scale-relative slope-position fractions."""
    size = _window_size(scale_m, dx, dz)
    # Uniform filters use a sliding window and remain practical at kilometer
    # radii; a giant Gaussian kernel would be needlessly expensive offline.
    local_mean = uniform_filter(h, size=size, mode="reflect")
    local_second = uniform_filter(h * h, size=size, mode="reflect")
    local_variance = np.maximum(local_second - local_mean * local_mean, 0.0)
    local_std = np.sqrt(local_variance)
    raw = h - local_mean
    standardized = np.divide(
        raw, local_std,
        out=np.zeros_like(raw, dtype=np.float64),
        where=local_std > 1e-6,
    )

    flat = (slope_deg <= 2.0) & (standardized > -1.0) & (standardized < 1.0)
    ridge = standardized >= 1.0
    valley = standardized <= -1.0
    upper = (standardized >= 0.5) & (standardized < 1.0) & ~flat
    lower = (standardized > -1.0) & (standardized <= -0.5) & ~flat
    middle = ~(flat | ridge | valley | upper | lower)
    masks = {
        "ridge_peak": ridge,
        "upper_slope": upper,
        "midslope": middle,
        "lower_slope": lower,
        "valley": valley,
        "flat": flat,
    }
    fractions = {name: float(np.mean(mask)) for name, mask in masks.items()}
    return {
        "raw_tpi_m": _quantiles(raw),
        "standardized_tpi": _quantiles(standardized),
        "landform_position_fraction": fractions,
    }


def _curvature(gx, gz, dx, dz):
    """Compute profile and plan curvature from metric first/second derivatives."""
    gxx = np.gradient(gx, dx, axis=1)
    gzz = np.gradient(gz, dz, axis=0)
    gxz = 0.5 * (
        np.gradient(gx, dz, axis=0)
        + np.gradient(gz, dx, axis=1)
    )
    gradient_sq = gx * gx + gz * gz
    flat = gradient_sq <= 1e-10

    plan_denominator = np.maximum(gradient_sq, 1e-10) ** 1.5
    plan = -(
        gxx * gz * gz - 2.0 * gxz * gx * gz + gzz * gx * gx
    ) / plan_denominator

    profile_denominator = (
        np.maximum(gradient_sq, 1e-10)
        * np.power(1.0 + gradient_sq, 1.5)
    )
    profile = -(
        gxx * gx * gx + 2.0 * gxz * gx * gz + gzz * gz * gz
    ) / profile_denominator

    plan[flat] = 0.0
    profile[flat] = 0.0
    laplacian = gxx + gzz
    return laplacian, plan, profile


def _local_relief(h, dx, dz, scale_m):
    size_z, size_x = _window_size(scale_m, dx, dz)
    if size_z > h.shape[0] or size_x > h.shape[1]:
        return None
    high = maximum_filter(h, size=(size_z, size_x), mode="reflect")
    low = minimum_filter(h, size=(size_z, size_x), mode="reflect")
    return high - low


def _tri_rms(h, offset):
    """RMS height difference to the eight neighbors at a given cell offset."""
    rows, cols = h.shape
    if offset * 2 >= min(rows, cols):
        return None
    center = h[offset:rows-offset, offset:cols-offset]
    sum_squared = np.zeros_like(center, dtype=np.float64)
    for dz in (-offset, 0, offset):
        for dx in (-offset, 0, offset):
            if dx == 0 and dz == 0:
                continue
            neighbor = h[offset+dz:rows-offset+dz,
                         offset+dx:cols-offset+dx]
            difference = neighbor - center
            sum_squared += difference * difference
    return np.sqrt(sum_squared / 8.0)


def statistics(h, dx, dz):
    h = np.asarray(h, dtype=np.float64)
    if h.ndim != 2 or min(h.shape) < 32 or not np.isfinite(h).all():
        raise ValueError("need finite DEM with at least 32x32 cells")
    if not np.isfinite([dx, dz]).all() or min(dx, dz) <= 0:
        raise ValueError("invalid metric grid")
    if h.size > 4_000_000:
        raise ValueError("crop to <=4 million source pixels")

    gz, gx = np.gradient(h, dz, dx)
    slope = np.degrees(np.arctan(np.hypot(gx, gz)))
    laplacian, plan_curvature, profile_curvature = _curvature(gx, gz, dx, dz)

    amplitudes = {}
    for scale in (10, 30, 100, 300, 1000, 3000):
        if not _valid_scale(scale, dx, dz, *h.shape):
            continue
        smooth = uniform_filter(h, size=_window_size(scale, dx, dz), mode="reflect")
        amplitudes[str(scale)] = float(np.sqrt(np.mean((h - smooth) ** 2)))

    tpi = {}
    for scale in TPI_SCALES_M:
        if _valid_scale(scale, dx, dz, *h.shape):
            tpi[str(scale)] = _tpi_signature(h, slope, dx, dz, scale)

    local_relief = {}
    for scale in LOCAL_RELIEF_SCALES_M:
        if not _valid_scale(scale, dx, dz, *h.shape):
            continue
        values = _local_relief(h, dx, dz, scale)
        if values is not None:
            local_relief[str(scale)] = _quantiles(values)

    tri = {}
    for offset in TRI_OFFSETS_CELLS:
        values = _tri_rms(h, offset)
        if values is not None:
            tri[str(offset)] = _quantiles(values)

    semivariograms = {}
    for lag in (1, 2, 4, 8, 16, 32):
        if lag >= min(h.shape):
            continue
        semivariograms[str(lag)] = {
            "lag_x_m": lag * dx,
            "lag_z_m": lag * dz,
            "x_m2": float(0.5 * np.mean((h[:, lag:] - h[:, :-lag]) ** 2)),
            "z_m2": float(0.5 * np.mean((h[lag:, :] - h[:-lag, :]) ** 2)),
        }

    q = _quantiles(h)
    return {
        "min_m": float(h.min()),
        "max_m": float(h.max()),
        "elevation_m": q,
        "relief_p95_p05_m": q["p95"] - q["p05"],
        "slope_deg": _quantiles(slope),
        "laplacian_per_m": _quantiles(laplacian),
        "abs_laplacian_per_m": _quantiles(np.abs(laplacian)),
        "plan_curvature_per_m": _quantiles(plan_curvature),
        "abs_plan_curvature_per_m": _quantiles(np.abs(plan_curvature)),
        "profile_curvature_per_m": _quantiles(profile_curvature),
        "abs_profile_curvature_per_m": _quantiles(np.abs(profile_curvature)),
        "residual_rms_m_by_smoothing_m": amplitudes,
        "topographic_position_index_by_scale_m": tpi,
        "local_relief_m_by_scale_m": local_relief,
        "tri_rms_m_by_neighbor_offset_cells": tri,
        "semivariograms": semivariograms,
        "native_spacing_m": [dx, dz],
        "rows": h.shape[0],
        "cols": h.shape[1],
    }


def measure(profile_id, dem, metadata):
    import rasterio

    catalog = load_catalog()
    if profile_id not in {p["id"] for p in catalog["profiles"]}:
        raise ValueError("unknown profile")
    for key in (
        "dataset", "source_url", "license_url", "vertical_datum",
        "sample_id", "source_sha256", "split", "surface_type", "elevation_unit",
    ):
        if not isinstance(metadata.get(key), str) or not metadata[key].strip():
            raise ValueError("missing metadata: " + key)
    if (metadata["split"] not in ("train", "holdout")
            or metadata["surface_type"] not in ("DTM", "DSM")
            or metadata["elevation_unit"] != "meter"):
        raise ValueError("invalid split, surface type, or vertical unit")

    digest = sha256_file(dem)
    if digest != metadata["source_sha256"]:
        raise ValueError("source hash mismatch")

    with rasterio.open(dem) as src:
        if src.crs is None or not src.crs.is_projected:
            raise ValueError("project to an appropriate local metric CRS first")
        factor = float(src.crs.linear_units_factor[1])
        transform = src.transform
        if abs(factor - 1) > 1e-10 or abs(transform.b) > 1e-10 or abs(transform.d) > 1e-10:
            raise ValueError("need axis-aligned metric grid")
        if src.width * src.height > 4_000_000:
            raise ValueError("crop to <=4 million pixels before reading")
        raster = src.read(1, masked=True).astype(np.float64)
        if np.ma.getmaskarray(raster).any():
            raise ValueError("NoData cells not allowed")
        stats = statistics(raster.data, abs(transform.a), abs(transform.e))
        crs = src.crs.to_string()
        bounds = [float(value) for value in src.bounds]
        geographic_bounds = [
            float(value) for value in transform_bounds(
                src.crs, "EPSG:4326", *src.bounds, densify_pts=41
            )
        ]
        area_m2 = float(src.width * abs(transform.a) * src.height * abs(transform.e))

    scale = catalog["scale"]
    eligibility = {"eligible": False, "reason": "sea-relative datum not confirmed"}
    if metadata.get("sea_relative_confirmed") is True:
        conversion = metadata.get("vertical_datum_conversion_source")
        offset = metadata.get("vertical_datum_offset_m")
        normalized = metadata.get("vertical_datum_normalized_to_msl") is True
        if not normalized or not isinstance(conversion, str) or not conversion.strip() or type(offset) is not int:
            eligibility = {
                "eligible": False,
                "reason": "requires documented MSL normalization and an integer datum offset",
            }
        else:
            try:
                low, high = metric_bounds(
                    stats["min_m"], stats["max_m"],
                    datum_offset_m=scale["sea_y"] + offset,
                    min_y=scale["min_y"], max_y=scale["max_y"],
                )
                eligibility = {
                    "eligible": True,
                    "min_y": low,
                    "max_y": high,
                    "vertical_datum_offset_m": offset,
                    "conversion_source": conversion,
                }
            except ValueError as exc:
                eligibility = {"eligible": False, "reason": str(exc)}

    detail_limit = max(stats["native_spacing_m"])
    native_resolution = {
        "one_meter_or_finer": detail_limit <= 1.0,
        "detail_limit_m": detail_limit,
        "status": (
            "native_1m_or_finer" if detail_limit <= 1.0
            else "coarser_source_no_subpixel_detail"
        ),
    }
    return {
        "schema": "realscale:geomorph_sample/v2",
        "metric_version": "multiscale_tpi_curvature_relief_tri_v1",
        "profile_id": profile_id,
        "status": "measured_statistics_not_runtime_fit",
        "source": {**metadata, "crs": crs},
        "stats": stats,
        "spatial": {
            "native_bounds_m": bounds,
            "geographic_bounds_deg": geographic_bounds,
            "area_m2": area_m2,
            "detail_limit_m": detail_limit,
            "crs": crs,
        },
        "strict_sea_relative_height_eligibility": eligibility,
        "native_resolution_eligibility": native_resolution,
        "limitations": [
            "No unobserved 1 m detail is inferred",
            "No vertical compression or datum guessing",
            "TPI is a scale-dependent slope-position signature, not a full geomorphon classification",
            "No runtime morphology or terrain-quality certification",
        ],
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--profile", required=True)
    parser.add_argument("--dem", type=Path, required=True)
    parser.add_argument("--metadata", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    result = measure(
        args.profile, args.dem,
        json.loads(args.metadata.read_text(encoding="utf-8")),
    )
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(
        json.dumps(result, indent=2, allow_nan=False) + "\n",
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
