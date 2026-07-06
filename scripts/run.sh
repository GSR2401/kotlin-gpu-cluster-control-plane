#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/out"
rm -rf "$OUT"
mkdir -p "$OUT"
kotlinc "$ROOT"/src/main/kotlin/com/shreyas/gpucontrol/*.kt \
  -jvm-target 20 \
  -include-runtime \
  -d "$OUT/gpu-control-plane.jar"
exec java --add-modules jdk.httpserver -jar "$OUT/gpu-control-plane.jar"
