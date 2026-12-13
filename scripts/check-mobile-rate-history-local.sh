#!/usr/bin/env bash
# Synthetic mobile counter-derived interval rates; no Android device required.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc app/src/main/java/com/doxaiz/netoptimizer/core/traffic/{TrafficRate,MobileRateHistory}.kt \
    scripts/MobileRateHistorySmoke.kt -include-runtime -d "$tmp/rates.jar"
java -jar "$tmp/rates.jar"
