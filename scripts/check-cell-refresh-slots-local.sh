#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/cellular
kotlinc "$src/CellRefreshGate.kt" "$src/CellRefreshSlots.kt" scripts/CellRefreshSlotsSmoke.kt -include-runtime -d "$tmp/refresh.jar"
java -jar "$tmp/refresh.jar"
