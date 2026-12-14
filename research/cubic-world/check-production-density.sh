#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
PROD="$ROOT/neoforge/src/main/java/org/realscale/neoforge"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
sources=()
while IFS= read -r path; do sources+=("$path"); done < <(find "$HERE/src/main" "$HERE/src/production" "$HERE/src/productionTest" -name '*.java' -print)
for name in DensityPerfSampler GeoMath TerrainArchetypeMath MountainReliefMath RealScalePerformanceProfile ExtendedSkyMath ExtendedVerticalMath RealScaleDomainComposition GrandOverworldCaveNetwork GrandOverworldCaveDesignV2; do
  sources+=("$PROD/$name.java")
done
javac --release 21 -Xlint:all -d "$OUT/classes" "${sources[@]}"
(cd "$OUT" && java -cp "$OUT/classes" org.realscale.neoforge.RealScaleCubeDensityChecks)
