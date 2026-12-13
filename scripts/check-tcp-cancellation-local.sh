#!/usr/bin/env bash
# Exercise production TCP cancellation with loopback and a simulated blocked socket.
# Requires JDK 17+, kotlinc 1.9+ and kotlinx-coroutines-core-jvm.jar.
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
kotlinc -cp "$coroutines" "$src/BoundedAbortRequests.kt" "$src/CancellableTcpAttempt.kt" "$src/TcpProbeSequence.kt" \
    scripts/TcpCancellationSmoke.kt -include-runtime -d "$tmp/tcp-cancellation.jar"
java -cp "$tmp/tcp-cancellation.jar:$coroutines" com.doxaiz.netoptimizer.core.net.TcpCancellationSmokeKt
