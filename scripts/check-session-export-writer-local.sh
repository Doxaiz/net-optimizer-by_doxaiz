#!/usr/bin/env bash
# Synthetic output streams; does not test Android storage providers.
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
kotlinc -cp "$coroutines" scripts/session-csv-stubs/SessionEntity.kt \
    app/src/main/java/com/doxaiz/netoptimizer/core/traffic/BoundedTrafficQueries.kt \
    app/src/main/java/com/doxaiz/netoptimizer/core/session/{SessionCsv,SessionExportLimiter,SessionExportWriter}.kt \
    scripts/SessionExportWriterSmoke.kt -include-runtime -d "$tmp/writer.jar"
java -cp "$tmp/writer.jar:$coroutines" com.doxaiz.netoptimizer.core.session.SessionExportWriterSmokeKt
