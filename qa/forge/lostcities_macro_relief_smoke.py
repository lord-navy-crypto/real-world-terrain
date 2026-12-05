#!/usr/bin/env python3
"""Generate and audit real Forge 1.20.1 Anvil terrain for Lost Cities compatibility.

This is an integration test, not a density-function or preset-name assertion:
it boots the dedicated server, forces Natural Automate, loads distant chunks,
then reads the saved OCEAN_FLOOR heightmaps from the resulting Anvil regions.
"""
from __future__ import annotations

import csv
import json
import math
import os
import re
import signal
import socket
import statistics
import struct
import subprocess
import sys
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "qa" / "neoforge"))
from realscale_headless_qa import iter_region_chunks, surface_height  # noqa: E402

MIN_Y = -64
WORLD_HEIGHT = 2096
SEA_LEVEL = 63
RCON_PORT = int(os.environ.get("REALSCALE_RCON_PORT", "25575"))
RCON_PASSWORD = os.environ.get("REALSCALE_RCON_PASSWORD", "realscale-ci-macro-20261201")
RCON_TIMEOUT = 240
CHUNK_TIMEOUT = 120


class Rcon:
    def __init__(self) -> None:
        self.sock = socket.create_connection(("127.0.0.1", RCON_PORT), timeout=12)
        self.sock.settimeout(RCON_TIMEOUT)
        self.sequence = 100

        response = self._command(3, RCON_PASSWORD, authenticate=True)
        if response is None:
            raise RuntimeError("RCON authentication did not return a response")

    def _read_exact(self, count: int) -> bytes:
        parts = []
        remaining = count
        while remaining:
            part = self.sock.recv(remaining)
            if not part:
                raise EOFError("Minecraft closed the RCON connection")
            parts.append(part)
            remaining -= len(part)
        return b"".join(parts)

    def _command(self, packet_type: int, command: str, authenticate: bool = False) -> str:
        self.sequence += 1
        request_id = self.sequence
        payload = (
            struct.pack("<ii", request_id, packet_type)
            + command.encode("utf-8")
            + b"\x00\x00"
        )
        self.sock.sendall(struct.pack("<i", len(payload)) + payload)

        for _ in range(8):
            length = struct.unpack("<i", self._read_exact(4))[0]
            if length < 10 or length > 100000:
                raise RuntimeError("Invalid RCON packet length: " + str(length))
            packet = self._read_exact(length)
            response_id, response_type = struct.unpack_from("<ii", packet, 0)
            response = packet[8:-2].decode("utf-8", errors="replace")
            if response_id == -1:
                raise RuntimeError("Minecraft rejected RCON authentication")
            if response_id != request_id:
                continue
            if authenticate and response_type != 2:
                continue
            return response
        raise RuntimeError("No RCON response to: " + command[:100])

    def send(self, command: str) -> str:
        response = self._command(2, command)
        print("RCON", command, "=>", response[:220], flush=True)
        rejected = (
            "unknown command",
            "incorrect argument",
            "no chunks were marked",
            "commands.generic.exception",
            "not a valid",
        )
        if any(token in response.lower() for token in rejected):
            raise RuntimeError("Minecraft rejected command " + command + ": " + response)
        return response

    def close(self) -> None:
        try:
            self.sock.close()
        except OSError:
            pass


def start_server(workspace: Path):
    proc = subprocess.Popen(
        ["bash", "run.sh", "nogui"],
        cwd=workspace,
        stdin=subprocess.DEVNULL,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        bufsize=1,
        start_new_session=True,
    )
    lines: list[str] = []
    ready = threading.Event()

    def drain() -> None:
        assert proc.stdout is not None
        for line in proc.stdout:
            lines.append(line)
            if "Done (" in line and "For help" in line:
                ready.set()
            if "REALSCALE_" in line or "Done (" in line:
                print("SERVER", line.rstrip(), flush=True)

    reader = threading.Thread(target=drain, daemon=True)
    reader.start()
    deadline = time.monotonic() + 480
    while time.monotonic() < deadline:
        if ready.wait(timeout=1):
            print("LOSTCITIES_MACRO_SERVER_READY", flush=True)
            return proc, reader, lines
        if proc.poll() is not None:
            break

    tail = "".join(lines[-100:])
    raise RuntimeError("Forge server did not reach Done state. Log tail:\n" + tail)


def connect_rcon(proc: subprocess.Popen) -> Rcon:
    last_error = None
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline and proc.poll() is None:
        try:
            return Rcon()
        except (OSError, EOFError) as exc:
            last_error = exc
            time.sleep(1)
    raise RuntimeError("Could not connect to Minecraft RCON: " + repr(last_error))


def sample_base_height(rcon: Rcon, x: int, z: int) -> int:
    """Bounded one-column generator query; not persisted terrain evidence."""
    previous = rcon.sock.gettimeout()
    rcon.sock.settimeout(45)
    try:
        reply = rcon.send(f"realscale_macro_height {x + 8} {z + 8}")
    finally:
        rcon.sock.settimeout(previous)
    match = re.search(r"REALSCALE_MACRO_BASE_HEIGHT x=(-?\d+) z=(-?\d+) y=(-?\d+)", reply)
    if not match:
        raise RuntimeError("Missing generator height response at " + repr((x, z)) + ": " + reply)
    px, pz, y = map(int, match.groups())
    if (px, pz) != (x + 8, z + 8) or not MIN_Y <= y < MIN_Y + WORLD_HEIGHT:
        raise RuntimeError("Invalid generator height response: " + reply)
    return y


def select_sample_centers(rcon: Rcon):
    # Predetermined 32 km window, independent of biome IDs and their search cost.
    origin = (0, 0)
    coarse = {(i, j): sample_base_height(rcon, i * 4096, j * 4096)
              for i in range(-4, 5) for j in range(-4, 5)}
    tpi = topographic_position(coarse)
    interior = [k for k in tpi if abs(k[0]) < 4 and abs(k[1]) < 4]
    if not interior:
        raise RuntimeError("No interior prescan points")
    peak = max(interior, key=lambda k: (coarse[k], tpi[k]))
    inland = [k for k in interior if coarse[k] >= SEA_LEVEL + 2 and k != peak]
    # A missing inland valley is NOT silently accepted: use the lowest TPI
    # candidate, then let the persisted-terrain gates decide the result.
    low = min(inland or [k for k in interior if k != peak],
              key=lambda k: (tpi[k], coarse[k]))
    def location(k):
        return {"x": k[0] * 4096, "z": k[1] * 4096,
                "base_y": coarse[k], "tpi": tpi[k],
                "source": "generator_prescan_only"}
    base = {(i * 4096, j * 4096): h for (i, j), h in coarse.items()}
    return origin, location(peak), location(low), base


def snap512(value: int) -> int:
    return math.floor(value / 512) * 512


def build_sample_points(mountain_center: tuple[int, int], valley_center: tuple[int, int], macro_center=(0, 0)):
    mx, mz = map(snap512, mountain_center)
    vx, vz = map(snap512, valley_center)
    cx, cz = macro_center

    mountain_fine = {
        (mx + i * 512, mz + j * 512)
        for i in range(-2, 3)
        for j in range(-2, 3)
    }
    mountain_coarse = {
        (cx + i * 4096, cz + j * 4096)
        for i in range(-4, 5)
        for j in range(-4, 5)
    }
    valley_fine = {
        (vx + i * 512, vz + j * 512)
        for i in range(-2, 3)
        for j in range(-2, 3)
    }
    points = sorted(mountain_fine | mountain_coarse | valley_fine)
    if len(points) > 256:
        raise RuntimeError(f"Macro probe exceeded the 256-chunk safety limit: {len(points)}")
    return {
        "mountain_fine": mountain_fine,
        "mountain_coarse": mountain_coarse,
        "valley_fine": valley_fine,
        "all": points,
    }


def await_chunk_loaded(rcon: Rcon, block_x: int, block_z: int) -> None:
    deadline = time.monotonic() + CHUNK_TIMEOUT
    command = (
        f"execute in minecraft:overworld if loaded {block_x} 128 {block_z} run seed"
    )
    while time.monotonic() < deadline:
        previous = rcon.sock.gettimeout()
        rcon.sock.settimeout(min(previous, max(0.1, deadline - time.monotonic())))
        try:
            response = rcon.send(command)
        finally:
            rcon.sock.settimeout(previous)
        if "Seed:" in response:
            return
        time.sleep(0.5)
    raise TimeoutError(
        f"Chunk at {block_x},{block_z} did not become fully loaded within "
        f"{CHUNK_TIMEOUT} seconds"
    )


def generate_sample_chunks(rcon: Rcon, points: list[tuple[int, int]]) -> None:
    total = len(points)
    for index, (x, z) in enumerate(points, start=1):
        block_x, block_z = x + 8, z + 8
        rcon.send(f"forceload add {block_x} {block_z}")
        await_chunk_loaded(rcon, block_x, block_z)
        if index % 8 == 0:
            rcon.send("save-all flush")
        rcon.send(f"forceload remove {block_x} {block_z}")
        if index % 10 == 0 or index == total:
            print(f"MACRO_TERRAIN_CHUNK_PROGRESS {index}/{total}", flush=True)
    rcon.send("save-all flush")
    print("MACRO_TERRAIN_ALL_CHUNKS_REQUESTED", total, flush=True)


def percentile(values: list[int], fraction: float) -> int:
    ordered = sorted(values)
    if not ordered:
        raise ValueError("Cannot calculate a percentile from an empty sample")
    return ordered[round((len(ordered) - 1) * fraction)]


def connected_components(cells: set[tuple[int, int]]) -> list[int]:
    remaining = set(cells)
    sizes = []
    while remaining:
        start = remaining.pop()
        stack = [start]
        size = 0
        while stack:
            x, z = stack.pop()
            size += 1
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    if dx == 0 and dz == 0:
                        continue
                    neighbour = (x + dx, z + dz)
                    if neighbour in remaining:
                        remaining.remove(neighbour)
                        stack.append(neighbour)
        sizes.append(size)
    return sorted(sizes, reverse=True)


def topographic_position(grid: dict[tuple[int, int], int]):
    result = {}
    for (i, j), height in grid.items():
        neighbours = [
            grid[(i + di, j + dj)]
            for di in (-1, 0, 1)
            for dj in (-1, 0, 1)
            if (di != 0 or dj != 0) and (i + di, j + dj) in grid
        ]
        if len(neighbours) >= 5:
            result[(i, j)] = height - statistics.median(neighbours)
    return result


def read_saved_samples(workspace: Path, world_name: str, points: list[tuple[int, int]]):
    world = workspace / world_name
    region_dir = world / "region"
    if not (world / "level.dat").is_file():
        raise FileNotFoundError("Minecraft did not save level.dat at " + str(world))
    regions = sorted(region_dir.glob("r.*.*.mca"))
    if not regions:
        raise FileNotFoundError("No saved Anvil region files under " + str(region_dir))

    targets = {(x // 16, z // 16) for x, z in points}
    found = {}
    for region in regions:
        if region.stat().st_size <= 8192:
            continue
        for root in iter_region_chunks(region):
            # Minecraft 1.20.1 stores chunk coordinates and heightmaps under
            # the legacy Level compound. Newer Anvil versions moved them to
            # the root. Normalize both layouts before auditing saved terrain.
            chunk = root.get("Level", root)
            key = (chunk.get("xPos"), chunk.get("zPos"))
            if key not in targets:
                continue
            if key in found:
                raise RuntimeError("Duplicate saved chunk coordinate " + repr(key))
            values = [
                surface_height(
                    chunk, local_x, local_z,
                    min_y=MIN_Y, height=WORLD_HEIGHT, heightmap="OCEAN_FLOOR",
                )
                for local_z in range(16)
                for local_x in range(16)
            ]
            values = [value for value in values if value is not None]
            if len(values) < 250:
                raise RuntimeError(
                    f"Chunk {key} has only {len(values)}/256 persisted OCEAN_FLOOR columns"
                )
            found[key] = {
                "median_y": int(statistics.median(values)),
                "center_y": surface_height(
                    chunk, 8, 8, min_y=MIN_Y, height=WORLD_HEIGHT,
                    heightmap="OCEAN_FLOOR",
                ),
                "p05_y": percentile(values, 0.05),
                "p95_y": percentile(values, 0.95),
                "columns": len(values),
            }

    missing = sorted(targets - set(found))
    if missing:
        raise RuntimeError(
            f"Only {len(found)}/{len(targets)} requested Anvil chunks were saved; "
            f"missing examples: {missing[:12]}"
        )

    by_point = {}
    for x, z in points:
        by_point[(x, z)] = found[(x // 16, z // 16)]
    return by_point, len(regions)


def make_grid(center: tuple[int, int], spacing: int, radius: int, samples):
    cx, cz = center
    return {
        (i, j): samples[(cx + i * spacing, cz + j * spacing)]["median_y"]
        for i in range(-radius, radius + 1)
        for j in range(-radius, radius + 1)
    }


def grid_metrics(grid: dict[tuple[int, int], int]):
    values = list(grid.values())
    tpi = topographic_position(grid)
    return {
        "count": len(values),
        "min": min(values),
        "p05": percentile(values, 0.05),
        "p25": percentile(values, 0.25),
        "median": percentile(values, 0.50),
        "p75": percentile(values, 0.75),
        "p95": percentile(values, 0.95),
        "max": max(values),
        "p95_minus_p05": percentile(values, 0.95) - percentile(values, 0.05),
        "tpi_min": min(tpi.values()) if tpi else None,
        "tpi_max": max(tpi.values()) if tpi else None,
        "tpi": tpi,
    }


def ascii_grid(grid, tpi, highland=None):
    rows = []
    for j in range(max(j for _, j in grid), min(j for _, j in grid) - 1, -1):
        chars = []
        for i in range(min(i for i, _ in grid), max(i for i, _ in grid) + 1):
            key = (i, j)
            h = grid[key]
            local = tpi.get(key, 0)
            if local >= 20 and h >= 120:
                chars.append("^")
            elif local <= -18 and h >= 65:
                chars.append("v")
            elif highland is not None and key in highland:
                chars.append("M")
            elif h <= SEA_LEVEL:
                chars.append("~")
            else:
                chars.append(".")
        rows.append("".join(chars))
    return rows


def audit_macro_relief(workspace: Path, world_name: str, sample_sets, sample_data, regions: int,
                       mountain_location, valley_location, seed: int, macro_center, base_heights):
    mountain_center = (
        snap512(mountain_location["x"]),
        snap512(mountain_location["z"]),
    ) if mountain_location else (16384, 16384)
    valley_center = (
        snap512(valley_location["x"]),
        snap512(valley_location["z"]),
    ) if valley_location else mountain_center

    fine = make_grid(mountain_center, 512, 2, sample_data)
    coarse = make_grid(macro_center, 4096, 4, sample_data)
    valley = make_grid(valley_center, 512, 2, sample_data)

    coarse_values = list(coarse.values())
    fine_values = list(fine.values())
    valley_values = list(valley.values())
    coarse_tpi = topographic_position(coarse)
    fine_tpi = topographic_position(fine)
    valley_tpi = topographic_position(valley)

    highland_threshold = max(160, percentile(coarse_values, 0.70))
    highland_cells = {
        key for key, height in coarse.items() if height >= highland_threshold
    }
    highland_components = connected_components(highland_cells)

    ridge_threshold = max(120, percentile(fine_values, 0.60))
    ridge_cells = {
        key for key, height in fine.items()
        if height >= ridge_threshold and fine_tpi.get(key, -999) >= 20
    }
    ridge_components = connected_components(ridge_cells)

    coarse_ridge_threshold = max(140, percentile(coarse_values, 0.60))
    coarse_ridge_cells = {
        key for key, height in coarse.items()
        if height >= coarse_ridge_threshold and coarse_tpi.get(key, -999) >= 20
    }
    coarse_ridge_components = connected_components(coarse_ridge_cells)

    mountain_valley_cells = {
        key for key, height in fine.items()
        if height >= 65 and fine_tpi.get(key, 999) <= -18
    }
    mountain_valley_components = connected_components(mountain_valley_cells)

    coarse_valley_cells = {
        key for key, height in coarse.items()
        if height >= 65 and coarse_tpi.get(key, 999) <= -18
    }
    coarse_valley_components = connected_components(coarse_valley_cells)

    valley_cells = {
        key for key, height in valley.items()
        if height >= 65 and valley_tpi.get(key, 999) <= -18
    }
    valley_components = connected_components(valley_cells)
    combined_valley_components = sorted(
        mountain_valley_components + coarse_valley_components + valley_components,
        reverse=True,
    )
    valley_tpi_values = (
        [fine_tpi[key] for key in mountain_valley_cells]
        + [coarse_tpi[key] for key in coarse_valley_cells]
        + [valley_tpi[key] for key in valley_cells]
    )
    valley_depth = max([max(0, -value) for value in valley_tpi_values] or [0])

    coarse_span = percentile(coarse_values, 0.95) - percentile(coarse_values, 0.05)
    # A building roof or other feature can raise OCEAN_FLOOR. Require the
    # persisted center column to agree with the pre-feature generator at most
    # sample sites, and retain individual deltas for audit. This is a proxy,
    # not a second world with Lost Cities disabled.
    deltas = [abs(sample_data[p]["center_y"] - base_heights[p]) for p in sample_sets["all"]]
    gates = {
        "generator_to_saved_center_p90_within_24_blocks": percentile(deltas, 0.90) <= 24,
        "macro_height_span_80m": coarse_span >= 80,
        "mountain_peak_180m": max(coarse_values) >= 180,
        "connected_highland_range": (
            len(highland_cells) >= 3
            and (highland_components[0] if highland_components else 0) >= 3
        ),
        "continuous_ridge": (
            (
                len(coarse_ridge_cells) >= 3
                and (coarse_ridge_components[0] if coarse_ridge_components else 0) >= 3
            )
            or (
                len(ridge_cells) >= 3
                and (ridge_components[0] if ridge_components else 0) >= 3
            )
        ),
        "valley_depression": (
            (
                len(coarse_valley_cells) >= 3
                and (coarse_valley_components[0] if coarse_valley_components else 0) >= 3
            )
            or (
                len(mountain_valley_cells) + len(valley_cells) >= 3
                and (combined_valley_components[0] if combined_valley_components else 0) >= 3
            )
        ) and valley_depth >= 18,
    }

    fine_rows = ascii_grid(fine, fine_tpi)
    coarse_rows = ascii_grid(coarse, coarse_tpi, highland_cells)
    valley_rows = ascii_grid(valley, valley_tpi)

    report = {
        "schema": "realscale:lostcities_macro_relief_audit/v1",
        "minecraft": "1.20.1",
        "loader": "Forge 47.4.0",
        "lost_cities": "7.4.11",
        "seed": seed,
        "generator": "realscale:natural_automate_v2",
        "dimension_type": "realscale:realism_max_overworld",
        "heightmap": "OCEAN_FLOOR",
        "world_min_y": MIN_Y,
        "world_height": WORLD_HEIGHT,
        "region_files": regions,
        "sampled_chunks": len(sample_data),
        "sampled_columns": sum(value["columns"] for value in sample_data.values()),
        "mountain_location": mountain_location,
        "valley_location": valley_location,
        "macro_center": list(macro_center),
        "generator_to_saved_center_abs_delta_p90": percentile(deltas, 0.90),
        "generator_to_saved_center_abs_delta_max": max(deltas),
        "mountain_fine_grid_512m": {
            "metrics": {k: v for k, v in grid_metrics(fine).items() if k != "tpi"},
            "ridge_threshold_y": ridge_threshold,
            "ridge_cells": len(ridge_cells),
            "ridge_components_largest_first": ridge_components[:10],
            "coarse_ridge_threshold_y": coarse_ridge_threshold,
            "coarse_ridge_cells": len(coarse_ridge_cells),
            "coarse_ridge_components_largest_first": coarse_ridge_components[:10],
            "mountain_valley_cells": len(mountain_valley_cells),
            "mountain_valley_components_largest_first": mountain_valley_components[:10],
            "ascii": fine_rows,
        },
        "mountain_coarse_grid_4096m": {
            "metrics": {k: v for k, v in grid_metrics(coarse).items() if k != "tpi"},
            "highland_threshold_y": highland_threshold,
            "highland_cells": len(highland_cells),
            "highland_components_largest_first": highland_components[:10],
            "coarse_valley_cells": len(coarse_valley_cells),
            "coarse_valley_components_largest_first": coarse_valley_components[:10],
            "ascii": coarse_rows,
        },
        "valley_grid_512m": {
            "metrics": {k: v for k, v in grid_metrics(valley).items() if k != "tpi"},
            "valley_cells": len(valley_cells),
            "valley_components_largest_first": valley_components[:10],
            "valley_depth_proxy_blocks": valley_depth,
            "ascii": valley_rows,
        },
        "gates": gates,
        "passed": all(gates.values()),
        "limitations": [
            "This is persisted Anvil heightmap evidence, not a rendered screenshot.",
            "The 512m and 4096m grids are sparse observations; connected sampled cells are proxies and do not prove continuity between sampled locations.",
            "OCEAN_FLOOR can include structures; generator-to-saved deltas are reported, not a full Lost Cities-off A/B comparison.",
            "The TPI valley-depth value is a local topographic-position proxy, not a surveyed absolute canyon depth.",
        ],
    }

    report_path = workspace / "lostcities-macro-relief-report.json"
    report_path.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")

    csv_path = workspace / "lostcities-macro-relief-grid.csv"
    with csv_path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream)
        writer.writerow([
            "group", "x", "z", "chunk_x", "chunk_z", "median_ocean_floor_y",
            "center_ocean_floor_y", "p05_y", "p95_y", "sampled_columns", "generator_base_y", "saved_minus_base_y",
        ])
        for group, points in (
            ("mountain_fine_512m", sample_sets["mountain_fine"]),
            ("mountain_coarse_4096m", sample_sets["mountain_coarse"]),
            ("valley_fine_512m", sample_sets["valley_fine"]),
        ):
            for x, z in sorted(points):
                value = sample_data[(x, z)]
                writer.writerow([
                    group, x, z, x // 16, z // 16, value["median_y"],
                    value["center_y"], value["p05_y"], value["p95_y"], value["columns"],
                    base_heights[(x, z)], value["center_y"] - base_heights[(x, z)],
                ])

    print("MOUNTAIN_FINE_GRID_512M", " ".join(fine_rows), sep="\n", flush=True)
    print("MOUNTAIN_COARSE_GRID_4096M", " ".join(coarse_rows), sep="\n", flush=True)
    print("VALLEY_GRID_512M", " ".join(valley_rows), sep="\n", flush=True)
    compact = {k: v for k, v in report.items() if k not in (
        "mountain_fine_grid_512m", "mountain_coarse_grid_4096m", "valley_grid_512m"
    )}
    compact["mountain_fine_metrics"] = report["mountain_fine_grid_512m"]["metrics"]
    compact["mountain_coarse_metrics"] = report["mountain_coarse_grid_4096m"]["metrics"]
    compact["valley_metrics"] = report["valley_grid_512m"]["metrics"]
    print("REALSCALE_MACRO_RELIEF_REPORT " + json.dumps(compact, sort_keys=True), flush=True)
    print("REALSCALE_MACRO_RELIEF_REPORT_FILE", report_path, flush=True)
    print("REALSCALE_MACRO_RELIEF_GRID_FILE", csv_path, flush=True)
    return report


def verify_lostcities_logs(workspace: Path):
    log_path = workspace / "logs" / "latest.log"
    if not log_path.is_file():
        raise FileNotFoundError("Forge latest.log was not written: " + str(log_path))
    log = log_path.read_text(encoding="utf-8", errors="replace")
    required = (
        "REALSCALE_NATURAL_AUTOMATE_FORCED",
        "REALSCALE_TERRAIN_FUNCTION_AUTHORITY",
        "REALSCALE_CUSTOM_FINAL_DENSITY_EXECUTED",
        "REALSCALE_CUSTOM_NATURAL_ARCHETYPE_EXECUTED",
        "source=RealScaleTerrainAuthority",
        "noiseSettings=realscale:natural_automate_v2",
        "dimensionType=realscale:realism_max_overworld",
        "REALSCALE_LOSTCITIES_TERRAIN_ANCHOR",
        "REALSCALE_LOSTCITIES_CITY_CHUNK",
        "REALSCALE_LOSTCITIES_BUILDING_CHUNK",
        "REALSCALE_LOSTCITIES_STRUCTURE_ONLY_ENABLED",
        "REALSCALE_LOSTCITIES_CITY_SURFACE_LEVELING_SKIPPED",
        "REALSCALE_LOSTCITIES_OUTSIDE_TERRAIN_SHAPING_SKIPPED",
        "REALSCALE_LOSTCITIES_BASE_TERRAIN_WRITE_SKIPPED",
    )
    missing = [marker for marker in required if marker not in log]
    if missing:
        raise RuntimeError("Lost Cities integration markers missing from latest.log: " + repr(missing))

    anchors = re.findall(
        r"REALSCALE_LOSTCITIES_TERRAIN_ANCHOR surfaceY=(-?\d+) cityGroundY=(-?\d+)",
        log,
    )
    mismatches = [(surface, ground) for surface, ground in anchors if surface != ground]
    city_chunks = len(re.findall(r"REALSCALE_LOSTCITIES_CITY_CHUNK", log))
    building_chunks = len(re.findall(r"REALSCALE_LOSTCITIES_BUILDING_CHUNK", log))
    structure_only = len(re.findall(r"REALSCALE_LOSTCITIES_STRUCTURE_ONLY_ENABLED", log))
    leveling = len(re.findall(r"REALSCALE_LOSTCITIES_CITY_SURFACE_LEVELING_SKIPPED", log))
    outside_shape = len(re.findall(r"REALSCALE_LOSTCITIES_OUTSIDE_TERRAIN_SHAPING_SKIPPED", log))
    base_writes = len(re.findall(r"REALSCALE_LOSTCITIES_BASE_TERRAIN_WRITE_SKIPPED", log))

    if not anchors or mismatches:
        raise RuntimeError("Lost Cities terrain anchors are absent or mismatched: " + repr(mismatches[:8]))
    if city_chunks < 1 or building_chunks < 1:
        raise RuntimeError(
            f"Lost Cities did not generate both city and building chunks: {city_chunks}/{building_chunks}"
        )
    if min(structure_only, leveling, outside_shape, base_writes) < 1:
        raise RuntimeError("Lost Cities structure-only terrain preservation was not exercised")
    forbidden = re.search(
        r"Error generating chunk|REALSCALE_LOSTCITIES_CITY_PROBE_FAILED|"
        r"Could not identify the world for Lost Cities BuildingInfo|Mixin apply failed|"
        r"REALSCALE_TERRAIN_AUTHORITY_FAILED",
        log,
    )
    if forbidden:
        raise RuntimeError("Lost Cities world generation error: " + forbidden.group(0))

    result = {
        "anchors": len(anchors),
        "city_chunks": city_chunks,
        "building_chunks": building_chunks,
        "structure_only": structure_only,
        "surface_leveling_skipped": leveling,
        "outside_terrain_shaping_skipped": outside_shape,
        "base_terrain_writes_skipped": base_writes,
    }
    print("REALSCALE_LOSTCITIES_INTEGRATION_PASS " + json.dumps(result, sort_keys=True), flush=True)
    return result


def main() -> int:
    workspace = Path.cwd()
    world_name = os.environ.get("REALSCALE_WORLD_NAME", "lostcities-worldgen-smoke")
    seed = int(os.environ.get("REALSCALE_WORLD_SEED", "41820731"))
    server_log_path = workspace / "lostcities-macro-relief-server.log"
    proc = None
    reader = None
    lines: list[str] = []
    rcon = None
    run_error = None

    try:
        proc, reader, lines = start_server(workspace)
        rcon = connect_rcon(proc)

        macro_center, mountain_location, valley_location, base_heights = select_sample_centers(rcon)
        mountain_center = (mountain_location["x"], mountain_location["z"])
        valley_center = (valley_location["x"], valley_location["z"])
        sample_sets = build_sample_points(mountain_center, valley_center, macro_center)
        for x, z in sample_sets["all"]:
            if (x, z) not in base_heights:
                base_heights[(x, z)] = sample_base_height(rcon, x, z)
        print("MACRO_TERRAIN_PRESCAN_COMPLETE", len(base_heights),
              mountain_location, valley_location, flush=True)
        print(
            "MACRO_TERRAIN_SAMPLE_PLAN",
            json.dumps({
                "mountain_center": mountain_center,
                "valley_center": valley_center,
                "mountain_fine_chunks": len(sample_sets["mountain_fine"]),
                "mountain_coarse_chunks": len(sample_sets["mountain_coarse"]),
                "valley_fine_chunks": len(sample_sets["valley_fine"]),
                "unique_chunks": len(sample_sets["all"]),
            }, sort_keys=True),
            flush=True,
        )
        generate_sample_chunks(rcon, sample_sets["all"])

    except Exception as exc:
        run_error = exc
    finally:
        if rcon is not None:
            try:
                rcon.send("save-all flush")
            except Exception as exc:
                print("RCON_SAVE_WARNING", repr(exc), flush=True)
            try:
                rcon.send("stop")
            except Exception as exc:
                print("RCON_STOP_WARNING", repr(exc), flush=True)
            rcon.close()

        if proc is not None and proc.poll() is None:
            try:
                proc.wait(timeout=180)
            except subprocess.TimeoutExpired:
                os.killpg(proc.pid, signal.SIGTERM)
                try:
                    proc.wait(timeout=30)
                except subprocess.TimeoutExpired:
                    os.killpg(proc.pid, signal.SIGKILL)
                    proc.wait()
        if reader is not None:
            reader.join(timeout=5)
        server_log_path.write_text("".join(lines), encoding="utf-8")

    if run_error is not None:
        raise run_error

    integration = verify_lostcities_logs(workspace)
    sample_data, region_count = read_saved_samples(workspace, world_name, sample_sets["all"])
    report = audit_macro_relief(
        workspace, world_name, sample_sets, sample_data, region_count,
        mountain_location, valley_location, seed, macro_center, base_heights,
    )
    report["lostcities_integration"] = integration
    report_path = workspace / "lostcities-macro-relief-report.json"
    report_path.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")

    if not report["passed"]:
        failed = [name for name, passed in report["gates"].items() if not passed]
        raise SystemExit("MACRO_TERRAIN_ACCEPTANCE_FAILED: " + ", ".join(failed))
    print("REALSCALE_LOSTCITIES_MACRO_RELIEF_PASS", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
