#!/usr/bin/env bash
# Synthetic Binder-like calls, not a real Android Data Saver setting.
set -euo pipefail
cd "$(dirname "$0")/.."
kotlin_bin=$(readlink -f "$(command -v kotlinc)")
kotlin_home=$(cd "$(dirname "$kotlin_bin")/.." && pwd)
coroutines=${COROUTINES_JAR:-"$kotlin_home/lib/kotlinx-coroutines-core-jvm.jar"}
[[ -f "$coroutines" ]] || { echo 'Set COROUTINES_JAR to kotlinx-coroutines-core-jvm.jar' >&2; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/traffic
kotlinc -cp "$coroutines" "$src/BoundedTrafficQueries.kt" "$src/DataSaverStatusReads.kt" \
    scripts/data-saver-stubs/Status.kt scripts/DataSaverStatusReadsSmoke.kt -include-runtime -d "$tmp/status.jar"
java -cp "$tmp/status.jar:$coroutines" com.doxaiz.netoptimizer.core.traffic.DataSaverStatusReadsSmokeKt
