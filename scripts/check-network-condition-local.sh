#!/usr/bin/env bash
# Synthetic NetworkCapabilities; no Android or live network access.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc app/src/main/java/com/doxaiz/netoptimizer/core/net/NetworkCondition.kt scripts/NetworkConditionSmoke.kt \
    -include-runtime -d "$tmp/network-conditions.jar"
java -jar "$tmp/network-conditions.jar"
