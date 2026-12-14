#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
find "$HERE/src/main" "$HERE/src/test" -name '*.java' -print > "$OUT/sources.txt"
# The research source tree has no spaces in its paths in GitHub; paths in a
# local checkout may have spaces, so pass sources via an array instead.
sources=()
while IFS= read -r path; do sources+=("$path"); done < "$OUT/sources.txt"
javac --release 21 -Xlint:all -d "$OUT/classes" "${sources[@]}"
java -cp "$OUT/classes" org.realscale.research.cubic.CubeResearchChecks "$@"
