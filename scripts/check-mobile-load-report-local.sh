#!/usr/bin/env bash
# Exercises synthetic counters only; no Android network or settings are accessed.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/traffic
kotlinc "$src/TrafficRate.kt" "$src/MobileLoadSample.kt" "$src/MobileLoadComparison.kt" \
    "$src/MobileLoadComparisonReport.kt" scripts/MobileLoadReportSmoke.kt -include-runtime -d "$tmp/mobile-load-report.jar"
java -jar "$tmp/mobile-load-report.jar"
