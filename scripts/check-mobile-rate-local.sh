#!/usr/bin/env bash
# Uses synthetic counters and events, not Android or a modem.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/traffic
kotlinc "$src/TrafficRate.kt" "$src/MobileRateContinuity.kt" "$src/MobileCounterRead.kt" scripts/MobileRateContinuitySmoke.kt \
    -include-runtime -d "$tmp/mobile-rate.jar"
java -jar "$tmp/mobile-rate.jar"
