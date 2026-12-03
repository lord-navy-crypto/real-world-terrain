# GeoMorph 72 — metric research foundation

This branch introduces a 72-type, 12-group candidate catalog. It is not a release of 72 fitted kernels. Six entries reference legacy calibration files; none is certified as strict metric runtime output. Candidate locations are research leads, not verified DEM acquisitions.

## Hard contract
* X/Y/Z: 1 block = 1 meter; no vertical or horizontal rescaling. Maintain local relief and slopes. With sea level Y=63, reject sea-relative elevations outside the dimension's allowed interval. A deliberate integral datum translation preserves local distances but cannot claim absolute altitude or shoreline fidelity; do not use it independently per tile.
* Do not change legacy registry IDs, existing saves, public presets, or rendering work. Introduce a versioned new generator only after acceptance.
* Distinguish actual source resolution from generated detail. Use projected metric DTM where possible; acquire 1 m lidar for fine morphology where available, and 10–90 m products for broad-scale fits. Record dataset, CRS, vertical datum, source and crop hashes, native spacing, licenses, train/holdout sites. Never claim interpolation creates observed 1 m detail.
* A future profile needs source measurements, joint parameter distribution, environmental eligibility, process compatibility, runtime implementation, saved-world comparisons and performance evidence. A catalog row is not a fit.

## Performance and integration targets (not measured)
* Index candidates by geology/process before regional selection. Plan once per region with bounded cache; do not scan 72 entries or allocate per voxel. Prototype uses stable seed/region ranking only after external eligibility filtering.
* A maximum of three active morphology kernels at a sample, including transitions; shared base terrain, river routing and erosion are separate budgeted stages. Preserve continuity across region borders using shared anchors/halo and compatible cross-fades. Do not simply switch at 4096 m boundaries.
* Proposed gates: paired same-machine cold and warm generation tests, same coordinates/seeds and JVM flags; median and p95 ms/chunk <= baseline × 1.05, peak heap <= baseline × 1.10; no generation-order differences or chunk seams. These are targets, not performance results.
* Keep hydrology graph cross-region and deterministic; water level, rock layers and caves must consume the same context. Solve closed depressions and overflow separately.
* Compare actual generated Anvil heightfields with independent metric DEM samples (elevation, slope, relief, curvature, wavelength, drainage and transition consistency). Reject incompatible height envelopes before generation; validate final terrain against the build bounds. Existing six density modifiers are not metric-certified.

## Check
`python3 research/geomorph/geomorph_contract.py`
`python3 -m unittest discover -s research/geomorph -p 'test_*.py'`

Next: source acquisition and meter-native fitting for first batch, shared process kernels, versioned runtime integration, deterministic boundary and benchmark gates. Catalog intentionally not on the chunk-generation hot path.
