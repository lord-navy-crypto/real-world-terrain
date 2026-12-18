# GeoMorph 100 research and validation

Sources: [Copernicus public DEM](https://registry.opendata.aws/copernicus-dem/), [USGS geomorphic derivatives](https://www.usgs.gov/ngp-standards-and-specifications/elevation-derived-hydrography-data-acquisition-specifications-16), [NPS Yosemite geology](https://www.nps.gov/yose/learn/nature/geology-exhibits.htm), [NPS volcanic landforms](https://www.nps.gov/mora/learn/nature/volcanic-features.htm). All new parameters start as authored candidates; geographic labels are analogs, not measured classifications.

The workflow exports actual Java heightfields for nine amplitude/wavelength choices and three seeds per each of four pilot shapes, then measures separate 1.92 km training and holdout windows in public 30 m GLO-30 DSM. It measures elevation relief, slopes and RMS increments at 30/120/360 m. It reports both original and selected parameter loss on holdout without silently changing any runtime values. DSM contains vegetation/buildings; 30 m cannot validate 1 m detail. A failure to access data is explicitly reported. More independent sites and finer DTM/LiDAR are needed before publishing empirical fits.

Separate real dedicated server jobs use two seeds for each height envelope, request distant full chunks and verify saved noise settings via NBT. Timings are hardware dependent. The package tests emit a warm kernel sampling benchmark and assert all 100 selected shapes remain inside the height budget. The pair-transition coefficient lookup is precomputed, preserving the old blend order. No claim of speedup before comparable measurements.

New world menu labels say GeoMorph 100 while prior Test 14/15 settings IDs remain byte-identical. New noise settings use explicit expanded_catalog=true; absent flag defaults to original 72 selection.

## Pilot evidence incorporated

The local reproducible GDAL run used five publicly downloaded GLO-30 tiles
and 108 actual Java candidate grids. Evidence including source URLs and
SHA-256, train/holdout metrics, and accepted parameters is in
`research/geomorph/calibration_pilot_evidence.json`. Exfoliation domes and
tributary gorges improved both losses, so those two macro amplitude and
wavelength values are used by the expanded catalog only. Lava flow lobes
and sand sheets got worse on held-out sites and retain original parameters.
These are two-site pilot adjustments, not validated geological models.
The CI reproducibility script keeps the original trial grid frozen.

## Local isolated transition benchmark

`research/geomorph/TransitionBenchmark.java` compares the original pair
formula with the precomputed coefficient path, alternating execution order.
8,192 deterministic input combinations were bit-identical; the recorded
seven-run median was 61.506 ns vs 26.558 ns per **blend operation** on the
development CPU. This is not a full chunk generation or FPS speedup.
The runnable benchmark uses the compiled pure-Java GeoMorph classes and
the same-package classpath; timing must be repeated on target systems.
