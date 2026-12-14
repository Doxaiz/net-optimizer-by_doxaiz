#!/usr/bin/env bash
# Synthetic blocked probes and callbacks; no Android networking required.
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
src=app/src/main/java/com/doxaiz/netoptimizer
kotlinc -cp "$coroutines" scripts/ping-plan-stubs/PingTypes.kt "$src/core/traffic/BoundedTrafficQueries.kt" \
    "$src/core/net/"{PingTestRunner,PingMeasurementPlan,PingResultValidity,TcpProbeSequence,TcpProbeSummary,TcpLatencyDistribution}.kt \
    "$src/core/session/SessionProbePolicy.kt" "$src/core/traffic/LoadProbeMessages.kt" "$src/ui/home/"{HomeCheckSummary,HomeCheckTarget,HomeLatencyDetails,HomeCopyReport}.kt \
    scripts/PingTestRunnerSmoke.kt -include-runtime -d "$tmp/ping.jar"
java -cp "$tmp/ping.jar:$coroutines" com.doxaiz.netoptimizer.core.net.PingTestRunnerSmokeKt
