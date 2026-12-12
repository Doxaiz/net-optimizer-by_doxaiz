#!/usr/bin/env bash
# Tests parser logic offline with a local PingTarget model stub; no DNS or network is used.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc scripts/target-stubs/com/doxaiz/netoptimizer/core/net/PingTarget.kt \
    app/src/main/java/com/doxaiz/netoptimizer/core/net/CustomTarget.kt \
    app/src/main/java/com/doxaiz/netoptimizer/core/traffic/ComparisonEndpoint.kt scripts/CustomTargetSmoke.kt \
    -include-runtime -d "$tmp/custom-target.jar"
java -jar "$tmp/custom-target.jar"
