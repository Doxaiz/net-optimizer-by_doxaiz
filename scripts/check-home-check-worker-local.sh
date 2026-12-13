#!/usr/bin/env bash
# Synthetic home-check worker and network changes; no real DNS or Android callbacks.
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
kotlinc -cp "$coroutines" scripts/ping-plan-stubs/{PingTypes,DnsTypes}.kt \
    "$src/core/traffic/BoundedTrafficQueries.kt" "$src/core/net/"{PingTestRunner,PingResultValidity,TcpProbeSummary}.kt \
    "$src/core/dns/"{DnsSamples,DnsRanking}.kt "$src/ui/home/"{HomeCheckPlan,HomeDnsSummary}.kt \
    scripts/HomeCheckWorkerSmoke.kt -include-runtime -d "$tmp/home.jar"
java -cp "$tmp/home.jar:$coroutines" com.doxaiz.netoptimizer.ui.home.HomeCheckWorkerSmokeKt
