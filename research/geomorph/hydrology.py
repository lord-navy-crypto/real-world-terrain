#!/usr/bin/env python3
"""Deterministic DEM hydrology primitives for offline landform research.

The module builds a depression-filled D8 drainage graph from a projected,
metric DEM. It is an offline reference implementation, not a Minecraft
per-voxel runtime kernel. No biome information is read or produced.
"""
from __future__ import annotations

from collections import deque
import heapq
import math

import numpy as np


# Clockwise from north. Direction values are stable file/API values.
D8_OFFSETS = (
    (-1, 0), (-1, 1), (0, 1), (1, 1),
    (1, 0), (1, -1), (0, -1), (-1, -1),
)


def _validated_dem(dem, valid_mask=None):
    values = np.asarray(dem, dtype=np.float64)
    if values.ndim != 2 or min(values.shape) < 3:
        raise ValueError("DEM must be a two-dimensional grid at least 3x3")
    valid = np.isfinite(values)
    if valid_mask is not None:
        supplied = np.asarray(valid_mask, dtype=bool)
        if supplied.shape != values.shape:
            raise ValueError("valid_mask shape must match DEM")
        valid &= supplied
    if not np.any(valid):
        raise ValueError("DEM contains no valid cells")
    return values, valid


def priority_flood_fill(dem, valid_mask=None):
    """Fill closed depressions and return (filled, valid, rank, parent).

    NoData-adjacent cells are treated as drainage boundaries. The rank
    array records deterministic heap-pop order; parent points toward the
    outlet path chosen by Priority-Flood. These two arrays provide a
    cycle-free fallback across flats after depression filling.
    """
    values, valid = _validated_dem(dem, valid_mask)
    rows, cols = values.shape
    filled = values.copy()
    visited = np.zeros((rows, cols), dtype=bool)
    rank = np.full((rows, cols), -1, dtype=np.int64)
    parent = np.full((rows, cols), -1, dtype=np.int64)
    heap = []

    for row in range(rows):
        for col in range(cols):
            if not valid[row, col]:
                continue
            boundary = row == 0 or col == 0 or row == rows - 1 or col == cols - 1
            if not boundary:
                for dr, dc in D8_OFFSETS:
                    nr, nc = row + dr, col + dc
                    if not valid[nr, nc]:
                        boundary = True
                        break
            if boundary:
                visited[row, col] = True
                heapq.heappush(heap, (float(filled[row, col]), row * cols + col))

    pop_rank = 0
    while heap:
        elevation, flat_index = heapq.heappop(heap)
        row, col = divmod(flat_index, cols)
        rank[row, col] = pop_rank
        pop_rank += 1
        for dr, dc in D8_OFFSETS:
            nr, nc = row + dr, col + dc
            if not (0 <= nr < rows and 0 <= nc < cols):
                continue
            if not valid[nr, nc] or visited[nr, nc]:
                continue
            visited[nr, nc] = True
            filled[nr, nc] = max(float(values[nr, nc]), elevation)
            parent[nr, nc] = flat_index
            heapq.heappush(heap, (float(filled[nr, nc]), nr * cols + nc))

    if np.any(valid & (rank < 0)):
        raise RuntimeError("Priority-Flood did not visit every valid DEM cell")
    return filled, valid, rank, parent


def build_d8_graph(filled, valid_mask, rank, parent, dx_m, dz_m):
    """Build a deterministic, acyclic D8 graph from a filled DEM.

    Positive downhill gradients take precedence. On filled flats, the
    Priority-Flood parent is used; its earlier pop rank guarantees that
    flat routing cannot form cycles. Direction is -1 at outlets/NoData.
    """
    height = np.asarray(filled, dtype=np.float64)
    valid = np.asarray(valid_mask, dtype=bool)
    order = np.asarray(rank, dtype=np.int64)
    parents = np.asarray(parent, dtype=np.int64)
    if height.ndim != 2 or valid.shape != height.shape or order.shape != height.shape or parents.shape != height.shape:
        raise ValueError("filled, mask, rank and parent arrays must have matching 2-D shapes")
    if not (math.isfinite(dx_m) and math.isfinite(dz_m) and dx_m > 0 and dz_m > 0):
        raise ValueError("cell dimensions must be finite positive meters")

    rows, cols = height.shape
    downstream = np.full((rows, cols), -1, dtype=np.int64)
    direction = np.full((rows, cols), -1, dtype=np.int8)
    slope_deg = np.zeros((rows, cols), dtype=np.float64)
    distances = tuple(math.hypot(dc * dx_m, dr * dz_m) for dr, dc in D8_OFFSETS)

    for row in range(rows):
        for col in range(cols):
            if not valid[row, col]:
                continue
            best_slope = 0.0
            best_index = -1
            best_direction = -1
            current = float(height[row, col])
            for code, (dr, dc) in enumerate(D8_OFFSETS):
                nr, nc = row + dr, col + dc
                if not (0 <= nr < rows and 0 <= nc < cols and valid[nr, nc]):
                    continue
                drop = current - float(height[nr, nc])
                gradient = drop / distances[code]
                if gradient > best_slope + 1e-12:
                    best_slope = gradient
                    best_index = nr * cols + nc
                    best_direction = code

            if best_index < 0:
                candidate = int(parents[row, col])
                if candidate >= 0:
                    pr, pc = divmod(candidate, cols)
                    if valid[pr, pc] and order[pr, pc] < order[row, col]:
                        best_index = candidate
                        best_direction = next(
                            code for code, (dr, dc) in enumerate(D8_OFFSETS)
                            if row + dr == pr and col + dc == pc
                        )
                        best_slope = max(
                            0.0,
                            (current - float(height[pr, pc]))
                            / distances[best_direction],
                        )

            downstream[row, col] = best_index
            direction[row, col] = best_direction
            slope_deg[row, col] = math.degrees(math.atan(best_slope))

    for row, col in zip(*np.nonzero(valid)):
        target = int(downstream[row, col])
        if target >= 0:
            tr, tc = divmod(target, cols)
            if order[tr, tc] >= order[row, col] and height[tr, tc] >= height[row, col] - 1e-12:
                raise RuntimeError("D8 graph contains a non-descending flat edge")
    return downstream, direction, slope_deg


def accumulate_d8(downstream, valid_mask, cell_area_m2):
    """Return contributing cell count, area in m², and Strahler order."""
    graph = np.asarray(downstream, dtype=np.int64)
    valid = np.asarray(valid_mask, dtype=bool)
    if graph.ndim != 2 or graph.shape != valid.shape:
        raise ValueError("downstream and valid_mask must have matching 2-D shapes")
    if not math.isfinite(cell_area_m2) or cell_area_m2 <= 0:
        raise ValueError("cell_area_m2 must be finite and positive")

    rows, cols = graph.shape
    size = rows * cols
    graph_flat = graph.ravel()
    valid_flat = valid.ravel()
    upstream_count = np.zeros(size, dtype=np.int32)
    for source in np.flatnonzero(valid_flat):
        target = int(graph_flat[source])
        if target >= 0:
            if target >= size or not valid_flat[target]:
                raise ValueError("D8 edge points outside the valid grid")
            upstream_count[target] += 1

    accumulation = np.zeros(size, dtype=np.float64)
    accumulation[valid_flat] = 1.0
    max_upstream_order = np.zeros(size, dtype=np.int16)
    max_order_count = np.zeros(size, dtype=np.int32)
    strahler = np.zeros(size, dtype=np.int16)
    queue = deque(int(i) for i in np.flatnonzero(valid_flat & (upstream_count == 0)))
    processed = 0

    while queue:
        source = queue.popleft()
        processed += 1
        if strahler[source] == 0:
            strahler[source] = 1
        target = int(graph_flat[source])
        if target < 0:
            continue
        accumulation[target] += accumulation[source]
        source_order = int(strahler[source])
        if source_order > max_upstream_order[target]:
            max_upstream_order[target] = source_order
            max_order_count[target] = 1
        elif source_order == max_upstream_order[target]:
            max_order_count[target] += 1
        upstream_count[target] -= 1
        if upstream_count[target] == 0:
            strahler[target] = max_upstream_order[target] + (
                1 if max_order_count[target] >= 2 else 0
            )
            queue.append(target)

    valid_count = int(np.count_nonzero(valid_flat))
    if processed != valid_count:
        raise RuntimeError("D8 graph contains a cycle or an unreachable component")

    counts = accumulation.reshape(graph.shape)
    area = counts * float(cell_area_m2)
    orders = strahler.reshape(graph.shape)
    counts[~valid] = 0.0
    area[~valid] = 0.0
    orders[~valid] = 0
    return counts, area, orders


def analyze_hydrology(dem, dx_m, dz_m, channel_threshold_area_m2, valid_mask=None):
    """Run depression filling, D8 routing, accumulation and channel extraction."""
    if not math.isfinite(channel_threshold_area_m2) or channel_threshold_area_m2 <= 0:
        raise ValueError("channel threshold must be finite and positive")
    values, _ = _validated_dem(dem, valid_mask)
    filled, valid, rank, parent = priority_flood_fill(values, valid_mask)
    downstream, direction, slope_deg = build_d8_graph(
        filled, valid, rank, parent, dx_m, dz_m
    )
    counts, area, order = accumulate_d8(downstream, valid, dx_m * dz_m)
    channel = valid & (area >= channel_threshold_area_m2)
    return {
        "filled_dem_m": filled,
        "pit_fill_depth_m": np.where(valid, filled - values, np.nan),
        "valid_mask": valid,
        "flow_direction_d8": direction,
        "downstream_flat_index": downstream,
        "flow_accumulation_cells": counts,
        "contributing_area_m2": area,
        "strahler_order": order,
        "slope_to_downstream_deg": slope_deg,
        "channel_mask": channel,
        "diagnostics": {
            "valid_cell_count": int(np.count_nonzero(valid)),
            "outlet_count": int(np.count_nonzero(valid & (downstream < 0))),
            "total_contributing_area_m2": float(np.sum(area[valid & (downstream < 0)])),
            "cell_area_m2": float(dx_m * dz_m),
            "channel_threshold_area_m2": float(channel_threshold_area_m2),
        },
    }
