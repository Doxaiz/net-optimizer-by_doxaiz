#!/usr/bin/env bash
# Loopback UDP and simulated vendor stalls; no public network.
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
src=app/src/main/java/com/doxaiz/netoptimizer/core/net
kotlinc -cp "$coroutines" "$src/BoundedAbortRequests.kt" "$src/KeepAliveLoop.kt" "$src/KeepAlivePulseRunner.kt" \
    scripts/KeepAlivePulseSmoke.kt -include-runtime -d "$tmp/keepalive.jar"
java -cp "$tmp/keepalive.jar:$coroutines" com.doxaiz.netoptimizer.core.net.KeepAlivePulseSmokeKt
