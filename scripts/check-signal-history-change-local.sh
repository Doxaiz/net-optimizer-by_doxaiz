#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/cellular
kotlinc "$src/SignalFreshness.kt" "$src/SignalHistory.kt" "$src/SignalStrengthDescription.kt" scripts/SignalHistoryChangeSmoke.kt -include-runtime -d "$tmp/history.jar"
java -jar "$tmp/history.jar"
