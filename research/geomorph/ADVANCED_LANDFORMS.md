# Advanced process-shaped landform kernels

This tranche adds five additional offline geometric templates:

- volcanic edifice with crater depression and annular rim;
- karst doline with bowl and dissolution rim;
- alluvial fan with a sector envelope and diverging distributary cuts;
- coastal terrace profile with two risers and a wave notch;
- wind-aligned yardang ridges with narrow grooves and optional along-axis modulation.

Run the tests:

~~~bash
python3 -m unittest discover -s research/geomorph -p 'test_advanced_landforms.py' -v
~~~

These kernels add explicit geometry, not full process solvers. Volcanic evolution still needs eruption history and material rheology; karst needs dissolution and groundwater flow; alluvial fans need sediment supply and discharge history; coastal terraces need sea-level and wave-climate history; yardangs need wind direction and sediment/rock erodibility. No kernel changes Minecraft runtime generation or biome selection. Real DEM calibration and independent holdout validation remain required.
