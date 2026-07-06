#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/out/tests"
rm -rf "$OUT"
mkdir -p "$OUT"
kotlinc \
  "$ROOT"/src/main/kotlin/com/shreyas/gpucontrol/Models.kt \
  "$ROOT"/src/main/kotlin/com/shreyas/gpucontrol/ClusterService.kt \
  "$ROOT"/src/main/kotlin/com/shreyas/gpucontrol/Json.kt \
  "$ROOT"/src/test/kotlin/com/shreyas/gpucontrol/ClusterServiceTest.kt \
  -jvm-target 20 \
  -include-runtime \
  -d "$OUT/gpu-control-plane-tests.jar"
java -cp "$OUT/gpu-control-plane-tests.jar" com.shreyas.gpucontrol.ClusterServiceTest
