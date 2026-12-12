#!/usr/bin/env bash
# Hermetic lifecycle race test; uses production gates, no Android or modem.
# Requires JDK 17+ and kotlinc 1.9+.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/cellular
kotlinc "$src/CellRefreshGate.kt" "$src/SignalPollGate.kt" scripts/SignalPollSmoke.kt -include-runtime -d "$tmp/signal-poll.jar"
java -jar "$tmp/signal-poll.jar"
