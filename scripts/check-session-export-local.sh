#!/usr/bin/env bash
# Synthetic blocked work and cleanup only; does not access Android documents.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
kotlin_bin=$(readlink -f "$(command -v kotlinc)")
kotlin_home=$(cd "$(dirname "$kotlin_bin")/.." && pwd)
coroutines=${COROUTINES_JAR:-"$kotlin_home/lib/kotlinx-coroutines-core-jvm.jar"}
[[ -f "$coroutines" ]] || { echo 'Set COROUTINES_JAR to kotlinx-coroutines-core-jvm.jar' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc -cp "$coroutines" app/src/main/java/com/doxaiz/netoptimizer/core/traffic/BoundedTrafficQueries.kt \
    app/src/main/java/com/doxaiz/netoptimizer/core/session/SessionExportLimiter.kt scripts/SessionExportLimiterSmoke.kt \
    -include-runtime -d "$tmp/export.jar"
java -cp "$tmp/export.jar:$coroutines" com.doxaiz.netoptimizer.core.session.SessionExportLimiterSmokeKt
