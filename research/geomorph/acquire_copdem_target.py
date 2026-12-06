#!/usr/bin/env python3
"""Acquire and metric-project Copernicus GLO-90 macro reference DEM samples.

GLO-90 is a DSM, not a bare-earth DTM. This tool preserves that fact in the
metadata and never marks the sample as MSL-normalized or runtime-eligible.
Raw COGs and derived samples are written outside the repository by default.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import time
import urllib.request

import numpy as np


TARGETS_PATH = Path(__file__).resolve().parents[1] / "v1.1" / "data" / "terrain_dem_targets.json"
CATALOG_PATH = Path(__file__).resolve().with_name("catalog.json")
BUCKET_BASE = "https://copernicus-dem-90m.s3.amazonaws.com"
LICENSE_URL = "https://registry.opendata.aws/copernicus-dem/"
NODATA = -9999.0
MAX_DOWNLOAD_BYTES = 100 * 1024 * 1024


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def tile_name(tile):
    # The COG_30 filename token is the product code for GLO-90's 3-arcsecond
    # grid; it is not a claim of 30-arcsecond or 30-metre source resolution.
    if not isinstance(tile, str) or not re.fullmatch(r"[NS]\d{2}_00_[EW]\d{3}_00", tile):
        raise ValueError("tile must use the Copernicus 1-degree tile form, e.g. N27_00_E086_00")
    return "Copernicus_DSM_COG_30_" + tile + "_DEM"


def tile_url(tile):
    name = tile_name(tile)
    return f"{BUCKET_BASE}/{name}/{name}.tif"


def tile_bounds(tile):
    tile_name(tile)
    lat_sign, lat_digits, lon_sign, lon_digits = re.fullmatch(
        r"([NS])(\d{2})_00_([EW])(\d{3})_00", tile
    ).groups()
    lat = int(lat_digits)
    lon = int(lon_digits)
    south = lat if lat_sign == "N" else -lat
    north = south + 1.0
    west = lon if lon_sign == "E" else -lon
    east = west + 1.0
    return west, south, east, north


def utm_epsg_for(longitude, latitude):
    if not (math.isfinite(longitude) and math.isfinite(latitude)):
        raise ValueError("longitude and latitude must be finite")
    if not -180.0 <= longitude <= 180.0 or not -80.0 <= latitude <= 84.0:
        raise ValueError("target lies outside the UTM latitude/longitude domain")
    zone = min(60, max(1, int(math.floor((longitude + 180.0) / 6.0)) + 1))
    return (32600 if latitude >= 0 else 32700) + zone


def largest_valid_rectangle(mask):
    """Return the largest all-true rectangle as (row0, col0, row1, col1)."""
    valid = np.asarray(mask, dtype=bool)
    if valid.ndim != 2 or not valid.size:
        raise ValueError("valid mask must be a non-empty 2-D array")
    rows, cols = valid.shape
    heights = np.zeros(cols, dtype=np.int32)
    best_area = 0
    best = (0, 0, 0, 0)
    for row in range(rows):
        heights = np.where(valid[row], heights + 1, 0)
        stack = []
        for col in range(cols + 1):
            height = int(heights[col]) if col < cols else 0
            start = col
            while stack and stack[-1][1] > height:
                left, old_height = stack.pop()
                area = old_height * (col - left)
                if area > best_area:
                    best_area = area
                    best = (row - old_height + 1, left, row + 1, col)
                start = left
            if not stack or stack[-1][1] < height:
                stack.append((start, height))
    return best


def load_target(target_id):
    payload = json.loads(TARGETS_PATH.read_text(encoding="utf-8"))
    targets = {item["id"]: item for item in payload["targets"]}
    if target_id not in targets:
        raise ValueError(f"unknown DEM target: {target_id}")
    target = targets[target_id]
    bounds = target["study_window_degrees"]
    west, south, east, north = (
        float(bounds[key]) for key in ("west", "south", "east", "north")
    )
    tile_west, tile_south, tile_east, tile_north = tile_bounds(target["tile"])
    if not (
        tile_west - 1e-6 <= west < east <= tile_east + 1e-6
        and tile_south - 1e-6 <= south < north <= tile_north + 1e-6
    ):
        raise ValueError(f"study window for {target_id} is outside its declared 1-degree tile")
    return target


def validate_profile(profile_id):
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    profiles = {item["id"] for item in catalog["profiles"]}
    if profile_id not in profiles:
        raise ValueError(f"unknown GeoMorph profile: {profile_id}")


def download_cog(url, destination):
    destination = Path(destination)
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.exists() and destination.stat().st_size >= 8:
        with destination.open("rb") as stream:
            magic = stream.read(4)
        if magic in (b"II*\x00", b"MM\x00*"):
            return sha256_file(destination)

    temporary = destination.with_suffix(destination.suffix + ".part")
    request = urllib.request.Request(
        url,
        headers={"User-Agent": "RealScale-GeoMorph-DEM-Research/1.0"},
    )
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=90) as response:
                content_length = response.headers.get("Content-Length")
                if content_length and int(content_length) > MAX_DOWNLOAD_BYTES:
                    raise ValueError("source COG exceeds the 100 MiB acquisition limit")
                total = 0
                with temporary.open("wb") as stream:
                    while True:
                        chunk = response.read(1024 * 1024)
                        if not chunk:
                            break
                        total += len(chunk)
                        if total > MAX_DOWNLOAD_BYTES:
                            raise ValueError("source COG exceeded the 100 MiB acquisition limit")
                        stream.write(chunk)
            with temporary.open("rb") as stream:
                magic = stream.read(4)
            if magic not in (b"II*\x00", b"MM\x00*"):
                raise ValueError("downloaded object is not a TIFF COG")
            temporary.replace(destination)
            return sha256_file(destination)
        except Exception:
            temporary.unlink(missing_ok=True)
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)


def project_crop_to_utm(source_path, target, destination_path):
    import rasterio
    from affine import Affine
    from rasterio.crs import CRS
    from rasterio.warp import calculate_default_transform, reproject, Resampling
    from rasterio.windows import Window, from_bounds as window_from_bounds

    bounds = target["study_window_degrees"]
    west, south, east, north = (
        float(bounds[key]) for key in ("west", "south", "east", "north")
    )
    center_lon = (west + east) / 2.0
    center_lat = (south + north) / 2.0
    dst_crs = CRS.from_epsg(utm_epsg_for(center_lon, center_lat))

    with rasterio.open(source_path) as src:
        if src.crs is None or src.crs.to_epsg() != 4326:
            raise ValueError("expected Copernicus COG in EPSG:4326")
        window = window_from_bounds(west, south, east, north, transform=src.transform)
        window = window.round_offsets().round_lengths()
        window = window.intersection(Window(0, 0, src.width, src.height))
        if window.width < 32 or window.height < 32:
            raise ValueError("target crop is too small for geomorphometric analysis")

        source_masked = src.read(1, window=window, masked=True).astype(np.float32)
        source_data = source_masked.filled(NODATA)
        source_transform = src.window_transform(window)
        source_bounds = src.window_bounds(window)
        dst_transform, dst_width, dst_height = calculate_default_transform(
            src.crs, dst_crs, int(window.width), int(window.height), *source_bounds
        )
        destination = np.full(
            (dst_height, dst_width), NODATA, dtype=np.float32
        )
        reproject(
            source=source_data,
            destination=destination,
            src_transform=source_transform,
            src_crs=src.crs,
            src_nodata=NODATA,
            dst_transform=dst_transform,
            dst_crs=dst_crs,
            dst_nodata=NODATA,
            resampling=Resampling.bilinear,
        )

        valid = np.isfinite(destination) & (destination != NODATA)
        row0, col0, row1, col1 = largest_valid_rectangle(valid)
        if row1 - row0 < 32 or col1 - col0 < 32:
            raise ValueError("projected valid interior is too small after removing NoData edges")
        cropped = destination[row0:row1, col0:col1]
        cropped_transform = dst_transform * Affine.translation(col0, row0)

        profile = src.profile.copy()
        profile.update(
            driver="GTiff",
            width=int(cropped.shape[1]),
            height=int(cropped.shape[0]),
            count=1,
            dtype="float32",
            crs=dst_crs,
            transform=cropped_transform,
            nodata=None,
            compress="deflate",
            predictor=3,
            tiled=True,
            blockxsize=256,
            blockysize=256,
        )
        destination_path = Path(destination_path)
        destination_path.parent.mkdir(parents=True, exist_ok=True)
        with rasterio.open(destination_path, "w", **profile) as dst:
            dst.write(cropped.astype(np.float32), 1)
            dst.update_tags(
                dataset="Copernicus DEM GLO-90",
                surface_type="DSM",
                vertical_datum="EGM2008 geoid",
                source_tile=target["tile"],
                processing="bilinear reprojection and target-window crop",
            )

        return {
            "horizontal_crs": dst_crs.to_string(),
            "width": int(cropped.shape[1]),
            "height": int(cropped.shape[0]),
            "projected_spacing_m": [
                float(abs(cropped_transform.a)),
                float(abs(cropped_transform.e)),
            ],
            "target_window_degrees": {
                "west": west, "south": south, "east": east, "north": north,
            },
            "valid_rectangle_pixels": {
                "row0": int(row0), "col0": int(col0),
                "row1": int(row1), "col1": int(col1),
            },
            "resampling": "bilinear",
        }


def acquire_target(target_id, profile_id, split, out_dir):
    if split not in ("train", "holdout"):
        raise ValueError("split must be train or holdout")
    validate_profile(profile_id)
    target = load_target(target_id)
    name = tile_name(target["tile"])
    url = tile_url(target["tile"])
    root = Path(out_dir)
    raw_path = root / "raw" / target_id / f"{name}.tif"
    sample_id = f"{target_id}_glo90"
    dem_path = root / "samples" / target_id / f"{sample_id}_utm.tif"
    metadata_path = root / "samples" / target_id / f"{sample_id}.metadata.json"

    original_sha256 = download_cog(url, raw_path)
    processing = project_crop_to_utm(raw_path, target, dem_path)
    measurement_sha256 = sha256_file(dem_path)

    metadata = {
        "dataset": "Copernicus DEM GLO-90 (DSM)",
        "source_url": url,
        "license_url": LICENSE_URL,
        "vertical_datum": "EGM2008 geoid",
        "sample_id": sample_id,
        "source_sha256": measurement_sha256,
        "split": split,
        "surface_type": "DSM",
        "elevation_unit": "meter",
        "sea_relative_confirmed": False,
        "vertical_datum_normalized_to_msl": False,
        "target_id": target_id,
        "profile_id": profile_id,
        "source_tile": target["tile"],
        "source_resolution_arc_seconds": 3,
        "nominal_spacing_m": 90,
        "source_original_sha256": original_sha256,
        "source_original_filename": raw_path.name,
        "source_sha256_scope": "cropped_projected_measurement_raster",
        "processing": processing,
    }
    metadata_path.write_text(
        json.dumps(metadata, indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )
    return {
        "target_id": target_id,
        "profile_id": profile_id,
        "dem_path": str(dem_path),
        "metadata_path": str(metadata_path),
        "source_sha256": original_sha256,
        "measurement_sha256": measurement_sha256,
        "processing": processing,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--target", required=True, help="ID from terrain_dem_targets.json")
    parser.add_argument("--profile", required=True, help="GeoMorph catalog profile ID")
    parser.add_argument("--split", required=True, choices=("train", "holdout"))
    parser.add_argument("--out-dir", default="build/geomorph/dem")
    args = parser.parse_args()
    result = acquire_target(args.target, args.profile, args.split, args.out_dir)
    print(json.dumps(result, indent=2, sort_keys=True))


if __name__ == "__main__":
    main()
