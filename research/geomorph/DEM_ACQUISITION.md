# Copernicus GLO-90 macro DEM acquisition

This tool acquires one declared 1-degree Copernicus GLO-90 tile, crops the target study window, reprojects it to a local metric UTM grid, and writes provenance metadata compatible with measure_dem.py.

## Important data limitation

Copernicus GLO-90 is a **DSM**, not a bare-earth DTM. It includes vegetation and buildings, has nominal 90 m resolution, and uses the EGM2008 geoid vertical datum. It is suitable for macro-morphology references only. Do not use it to claim 1 m cliff detail, bare-rock profiles, or a measured underground lithology model. Prefer USGS 3DEP bare-earth DTM samples at 1 m or approximately 10 m where coverage exists.

The acquisition script records the original COG hash and the hash of the cropped/projected raster actually measured. It leaves sea-relative confirmation and MSL normalization false.

## Example

~~~bash
python3 research/geomorph/acquire_copdem_target.py \
  --target yosemite_glacial_valley \
  --profile u_valley \
  --split train \
  --out-dir build/geomorph/dem

python3 research/geomorph/measure_dem.py \
  --profile u_valley \
  --dem build/geomorph/dem/samples/yosemite_glacial_valley/yosemite_glacial_valley_glo90_utm.tif \
  --metadata build/geomorph/dem/samples/yosemite_glacial_valley/yosemite_glacial_valley_glo90.metadata.json \
  --out build/geomorph/dem/samples/yosemite_glacial_valley/yosemite_glacial_valley_glo90.metrics.json
~~~

Do not commit raw source tiles. Preserve the source URL, license URL, original hash, derived-raster hash, native resolution, vertical datum, projected CRS, target window and resampling method.

## Current target/profile mapping

- Everest/Himalaya → sharp_alpine_ridges
- Grand Canyon → incised_canyon
- Yosemite Valley → u_valley
- Hawaiʻi → shield_volcano
- Guilin → tower_karst
- Namib Sand Sea → linear_dunes

Each acquired target is an initial macro reference sample. Six different profiles do not constitute three training sites plus two holdout sites for any one profile. Additional geographically independent samples are required before aggregation or fitting.

## Run acquisition contract tests

~~~bash
python3 -m unittest discover -s research/geomorph -p 'test_acquire_copdem_target.py' -v
~~~
