#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
kotlinc scripts/traffic-ranking-stubs/AppTraffic.kt app/src/main/java/com/doxaiz/netoptimizer/core/traffic/{TrafficRanking,TrafficRate}.kt \
    scripts/TrafficRankingSmoke.kt -include-runtime -d "$tmp/traffic-ranking.jar"
java -jar "$tmp/traffic-ranking.jar"
