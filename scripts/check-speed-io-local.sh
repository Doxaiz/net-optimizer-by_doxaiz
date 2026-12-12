#!/usr/bin/env bash
# Hermetic production I/O smoke test; requires JDK 17+ and kotlinc 1.9+ on PATH.
# Uses only a local loopback HTTP server, not Android or the public speed-test service.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/net
kotlinc "$src/SpeedTestMode.kt" "$src/SpeedTestPlan.kt" "$src/DownloadProgress.kt" \
    "$src/UploadProgress.kt" "$src/TransferWatchdog.kt" "$src/LoadedLatency.kt" "$src/NativeMeasurements.kt" \
    "$src/TcpProbeSummary.kt" scripts/SpeedIoSmoke.kt -include-runtime -d "$tmp/speed-smoke.jar"
java --add-modules jdk.httpserver -jar "$tmp/speed-smoke.jar"
