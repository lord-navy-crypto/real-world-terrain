#!/usr/bin/env python3
"""Aggregate independent, provenance-checked DEM terrain signatures."""
import argparse
import json
import math
import re
from pathlib import Path

from geomorph_contract import load_catalog


LANDFORM_CLASSES = (
    "ridge_peak", "upper_slope", "midslope",
    "lower_slope", "valley", "flat",
)


def _overlap(a, b, epsilon=0.0):
    """Positive-area overlap, with a unit-aware tolerance for float round-off."""
    return (
        min(a[2], b[2]) - max(a[0], b[0]) > epsilon
        and min(a[3], b[3]) - max(a[1], b[1]) > epsilon
    )


def aggregate(profile, paths):
    if profile not in {p["id"] for p in load_catalog()["profiles"]}:
        raise ValueError("unknown profile")
    rows = [json.loads(Path(path).read_text(encoding="utf-8")) for path in paths]
    if not rows:
        raise ValueError("empty samples")

    ids = set()
    hashes = set()
    train = []
    holdout = []
    spatial_unverified = []
    surface_types = set()
    metric_versions = set()

    for row in rows:
        if (row.get("schema") != "realscale:geomorph_sample/v2"
                or row.get("profile_id") != profile):
            raise ValueError("incompatible sample schema or profile")
        source = row["source"]
        sample_id = source["sample_id"]
        digest = source["source_sha256"]
        if sample_id in ids or digest in hashes:
            raise ValueError("duplicate sample id or source hash")
        if not re.fullmatch(r"[0-9a-fA-F]{64}", digest):
            raise ValueError("invalid SHA-256 provenance")
        ids.add(sample_id)
        hashes.add(digest)
        if not row["strict_sea_relative_height_eligibility"]["eligible"]:
            continue
        if ("spatial" not in row or "native_bounds_m" not in row["spatial"]
                or "geographic_bounds_deg" not in row["spatial"]):
            raise ValueError("sample lacks spatial provenance")
        detail = float(row["spatial"]["detail_limit_m"])
        if not math.isfinite(detail) or detail <= 0:
            raise ValueError("invalid native DEM resolution")
        surface_types.add(source["surface_type"])
        metric_versions.add(row.get("metric_version"))
        if source["split"] == "train":
            train.append(row)
        elif source["split"] == "holdout":
            holdout.append(row)
        else:
            raise ValueError("unknown split")

    if len(surface_types) != 1:
        raise ValueError("do not mix DTM and DSM samples in one profile")
    if len(metric_versions) != 1 or None in metric_versions:
        raise ValueError("do not mix metric versions in one profile")
    eligible = train + holdout
    if len(train) < 3 or len(holdout) < 2:
        raise ValueError("need >=3 eligible train and >=2 holdout samples")

    for index, first in enumerate(eligible):
        for second in eligible[index + 1:]:
            source_a, source_b = first["source"], second["source"]
            spatial_a, spatial_b = first["spatial"], second["spatial"]
            if (source_a["crs"] == source_b["crs"]
                    and _overlap(spatial_a["native_bounds_m"],
                                 spatial_b["native_bounds_m"], epsilon=1e-6)):
                raise ValueError("overlapping DEM samples in the same projected CRS")
            bounds_a = spatial_a["geographic_bounds_deg"]
            bounds_b = spatial_b["geographic_bounds_deg"]
            if bounds_a[0] > bounds_a[2] or bounds_b[0] > bounds_b[2]:
                spatial_unverified.append([
                    source_a["sample_id"], source_b["sample_id"]
                ])
            elif _overlap(bounds_a, bounds_b, epsilon=1e-9):
                raise ValueError("geographic sample bounds overlap; samples are not independent")

    def common_keys(path):
        return sorted(set.intersection(*[
            set(row["stats"][path]) for row in eligible
        ]), key=lambda value: int(value))

    roughness_scales = common_keys("residual_rms_m_by_smoothing_m")
    tpi_scales = common_keys("topographic_position_index_by_scale_m")
    relief_scales = common_keys("local_relief_m_by_scale_m")
    tri_offsets = common_keys("tri_rms_m_by_neighbor_offset_cells")
    variogram_lags = common_keys("semivariograms")

    features = [
        "relief_p95_p05_m",
        "slope_p50_deg",
        "slope_p95_deg",
        "abs_laplacian_p95_per_m",
        "abs_plan_curvature_p95_per_m",
        "abs_profile_curvature_p95_per_m",
    ]
    features += [f"roughness_rms_{scale}m" for scale in roughness_scales]
    for scale in tpi_scales:
        features += [
            f"tpi_z_{quantile}_{scale}m"
            for quantile in ("p05", "p50", "p95")
        ]
        features += [
            f"landform_fraction_{name}_{scale}m"
            for name in LANDFORM_CLASSES
        ]
    for scale in relief_scales:
        features += [f"local_relief_{q}_{scale}m" for q in ("p50", "p95")]
    for offset in tri_offsets:
        features += [f"tri_rms_{q}_offset_{offset}_cells" for q in ("p50", "p95")]
    features += [
        f"semivariogram_log_anisotropy_lag_{lag}"
        for lag in variogram_lags
    ]

    def vector(row):
        stats = row["stats"]
        values = [
            stats["relief_p95_p05_m"],
            stats["slope_deg"]["p50"],
            stats["slope_deg"]["p95"],
            stats["abs_laplacian_per_m"]["p95"],
            stats["abs_plan_curvature_per_m"]["p95"],
            stats["abs_profile_curvature_per_m"]["p95"],
        ]
        values += [
            stats["residual_rms_m_by_smoothing_m"][scale]
            for scale in roughness_scales
        ]
        for scale in tpi_scales:
            tpi = stats["topographic_position_index_by_scale_m"][scale]
            values += [
                tpi["standardized_tpi"][quantile]
                for quantile in ("p05", "p50", "p95")
            ]
            values += [
                tpi["landform_position_fraction"][name]
                for name in LANDFORM_CLASSES
            ]
        for scale in relief_scales:
            values += [
                stats["local_relief_m_by_scale_m"][scale][q]
                for q in ("p50", "p95")
            ]
        for offset in tri_offsets:
            values += [
                stats["tri_rms_m_by_neighbor_offset_cells"][offset][q]
                for q in ("p50", "p95")
            ]
        values += [
            math.log1p(stats["semivariograms"][lag]["x_m2"])
            - math.log1p(stats["semivariograms"][lag]["z_m2"])
            for lag in variogram_lags
        ]
        if not all(math.isfinite(value) for value in values):
            raise ValueError("non-finite metric")
        return values

    resolutions = [float(row["spatial"]["detail_limit_m"]) for row in eligible]
    return {
        "schema": "realscale:geomorph_evidence/v3",
        "profile_id": profile,
        "status": "measured_distribution_not_runtime_fit",
        "metric_version": next(iter(metric_versions)),
        "features": features,
        "sample_counts": {"train": len(train), "holdout": len(holdout)},
        "native_resolution_m": {
            "min": min(resolutions),
            "max": max(resolutions),
            "all_samples_1m_or_finer": max(resolutions) <= 1.0,
        },
        "spatial_independence": {
            "checked": not spatial_unverified,
            "unverified_pairs": spatial_unverified,
        },
        "scale_support": {
            "roughness_m": roughness_scales,
            "tpi_m": tpi_scales,
            "local_relief_m": relief_scales,
            "tri_neighbor_offsets_cells": tri_offsets,
            "semivariogram_lags_cells": variogram_lags,
        },
        "train": [
            {"source": row["source"], "spatial": row["spatial"], "vector": vector(row)}
            for row in train
        ],
        "holdout": [
            {"source": row["source"], "spatial": row["spatial"], "vector": vector(row)}
            for row in holdout
        ],
        "warning": (
            "Distinct DEM samples and holdout vectors do not certify a physical "
            "process model. TPI/curvature/relief are measured terrain signatures, "
            "not a substitute for process-specific geomorphology or field validation. "
            "No detail below the coarsest native source resolution is inferred."
        ),
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--profile", required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("samples", nargs="+")
    args = parser.parse_args()
    result = aggregate(args.profile, args.samples)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(
        json.dumps(result, indent=2, allow_nan=False) + "\n",
        encoding="utf-8",
    )
