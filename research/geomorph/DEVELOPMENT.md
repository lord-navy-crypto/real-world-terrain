# GeoMorph 72 — development rules

## Non-negotiable research rules

- Treat all 72 profiles as unfitted candidates until measured training and holdout evidence exists.
- Never call authored prototype coefficients real-world calibrated.
- Never upsample a DEM and claim the finer output contains newly observed detail.
- Never mix DTM and DSM samples in one fit.
- Never combine samples with different metric schema versions.
- Require source hash, license, CRS, native spacing and vertical datum provenance.
- Require documented MSL normalization before strict sea-relative height fitting.
- Do not change the Minecraft runtime generator or biome registry from this research package.

## Current metric schema

- Sample: realscale:geomorph_sample/v2
- Metric version: multiscale_tpi_curvature_relief_tri_v1
- Aggregated evidence: realscale:geomorph_evidence/v3

Metric radii are expressed in meters and converted to the projected DEM grid. Unsupported scales are omitted rather than extrapolated.

## Tests

The GitHub Actions workflow .github/workflows/geomorph-metrics.yml installs the existing Python geospatial dependencies and runs:
- catalog and metric-bound contracts;
- DEM measurement tests using synthetic, known-shape rasters;
- provenance and vertical datum rejection tests;
- independent train/holdout aggregation tests.

The workflow does not build a runtime JAR or claim a world-generation speedup because this package is offline research tooling only.

## Next research steps

1. Build a small, diverse reference set for each broad process group.
2. Compare TPI, curvature, local relief and texture distributions across sites.
3. Add a full geomorphons pattern classifier as a separate, independently tested metric.
4. Add drainage-network signatures only with explicit depression handling and boundary continuity.
5. Fit candidate parameters against training sites and publish holdout errors before considering runtime integration.
