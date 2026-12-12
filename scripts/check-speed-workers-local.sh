#!/usr/bin/env bash
# Tests the production worker limiter with blocked simulated platform I/O, not Android.
set -euo pipefail
cd "$(dirname "$0")/.."
compiler=$(readlink -f "$(command -v kotlinc)")
coroutines=${COROUTINES_JAR:-"$(dirname "$(dirname "$compiler")")/lib/kotlinx-coroutines-core-jvm.jar"}
[[ -f "$coroutines" ]] || { echo 'Set COROUTINES_JAR to kotlinx-coroutines-core-jvm.jar' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc -cp "$coroutines" app/src/main/java/com/doxaiz/netoptimizer/core/net/BoundedSpeedWorkers.kt \
    app/src/main/java/com/doxaiz/netoptimizer/core/net/BoundedAbortRequests.kt \
    scripts/SpeedWorkersSmoke.kt scripts/SpeedAbortSmoke.kt -include-runtime -d "$tmp/workers.jar"
java -cp "$tmp/workers.jar:$coroutines" com.doxaiz.netoptimizer.core.net.SpeedWorkersSmokeKt
java -cp "$tmp/workers.jar:$coroutines" com.doxaiz.netoptimizer.core.net.SpeedAbortSmokeKt
