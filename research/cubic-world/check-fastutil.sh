#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
: "${FASTUTIL_JAR:?provide the verified fastutil 8.5.12 JAR path}"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
sources=()
while IFS= read -r path; do sources+=("$path"); done < <(find "$HERE/src/main" "$HERE/src/optional" -name '*.java' -print)
javac --release 21 -Xlint:all -cp "$FASTUTIL_JAR" -d "$OUT/classes" "${sources[@]}"
java -cp "$OUT/classes:$FASTUTIL_JAR" org.realscale.research.cubic.FastutilCubeIndexCheck
