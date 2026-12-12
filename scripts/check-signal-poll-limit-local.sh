#!/usr/bin/env bash
# Simulates cancellation around blocked modem calls; does not invoke Android or a modem.
set -euo pipefail
cd "$(dirname "$0")/.."
compiler=$(readlink -f "$(command -v kotlinc)")
coroutines=${COROUTINES_JAR:-"$(dirname "$(dirname "$compiler")")/lib/kotlinx-coroutines-core-jvm.jar"}
[[ -f "$coroutines" ]] || { echo 'Set COROUTINES_JAR to kotlinx-coroutines-core-jvm.jar' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc -cp "$coroutines" app/src/main/java/com/doxaiz/netoptimizer/core/cellular/BoundedSignalPolls.kt \
    scripts/SignalPollLimitSmoke.kt -include-runtime -d "$tmp/signal-poll-limit.jar"
java -cp "$tmp/signal-poll-limit.jar:$coroutines" com.doxaiz.netoptimizer.core.cellular.SignalPollLimitSmokeKt
