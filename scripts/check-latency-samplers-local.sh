#!/usr/bin/env bash
# Tests the production sampler limit with simulated blocked socket calls, no external network.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/net
kotlinc "$src/LatencySamplerSlots.kt" "$src/DownloadLatencyProbe.kt" "$src/LoadedLatency.kt" \
    "$src/NativeMeasurements.kt" "$src/TcpProbeSummary.kt" scripts/LatencySamplerSmoke.kt \
    -include-runtime -d "$tmp/latency.jar"
java -jar "$tmp/latency.jar"
