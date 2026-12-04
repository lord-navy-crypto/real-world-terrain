# DEM hydrology network reference kernel

This branch adds an offline, deterministic hydrology pipeline for projected DEM/DTM windows. It is deliberately independent of biome registries and does not alter Minecraft's runtime density graph.

## Implemented

- Priority-Flood depression filling with NoData-adjacent cells treated as outlets.
- Deterministic D8 flow direction on positive slopes.
- Cycle-free routing across flats using the Priority-Flood parent rank.
- Contributing cell count and area accumulation.
- Strahler stream order.
- Channel extraction from contributing-area thresholds.
- Diagnostics that reconcile total valid catchment area with outlet area.

## Run

~~~bash
python3 -m unittest discover -s research/geomorph -p 'test_hydrology.py' -v
~~~

## Scope and limitations

The output is a raster drainage network, not a sediment-transport or river-incision solver. D8 is a single-flow-direction method and can concentrate flow compared with multiple-flow-direction methods. Thresholds must be selected in physical units and calibrated against independent catchments. The current implementation processes one in-memory DEM window; large continental mosaics need tiled boundary exchange or an external hydrology engine.

The channel mask is a landform/hydrology signal only. It does not choose biomes, vegetation, or surface materials. Runtime adoption requires edge-continuity tests, multi-seed server tests, and performance measurements.
