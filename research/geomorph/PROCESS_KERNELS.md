# GeoMorph process kernels and DEM calibration

This branch adds the first process-specific shape kernels and an offline parameter fitter. The initial scope is deliberately limited to fluvial valleys, glacial U-shaped valleys and asymmetric aeolian dune trains.

## Why this is more than a profile label

Each kernel has a distinct geometric construction:

- Fluvial valleys use an oriented thalweg, optional meander centerline and a smooth concave cross-section.
- Glacial valleys use a finite-width floor and quadratic valley walls.
- Dune trains use an oriented asymmetric stoss ramp and lee slip-face approximation.

The fitting tool estimates vertical datum, regional plane, relief depth, cross-valley width and a process-specific width parameter from a training raster. Orientation and meander wavelength are explicit research inputs, not silently inferred.

## Run

~~~bash
python3 -m unittest discover -s research/geomorph -p 'test_process_kernels.py' -v
~~~

## Calibration policy

- Use projected DTM/DEM samples with known native resolution and vertical datum.
- Fit training samples only.
- Keep independent geographic holdouts out of optimization.
- Report RMSE, MAE, p95 absolute error and R².
- Do not set a catalog profile to runtime-verified from a low training error.
- Compare process signatures and holdout residuals before any Java port.

The kernels are geometric process proxies, not full landscape-evolution simulations. Fluvial incision still needs a routed drainage network and substrate-dependent erosion; glacial forms need flow/abrasion history; dunes need wind climate and sediment supply. The hydrology and structural-geology branches provide independent building blocks for these next steps.
