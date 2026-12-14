#!/usr/bin/env bash
# Production controller linked to synthetic Android, Compose, database, and probe stubs.
# Does not exercise a device, Binder, Room, actual cellular network, or a real lifecycle.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
kotlin_bin=$(readlink -f "$(command -v kotlinc)")
kotlin_home=$(cd "$(dirname "$kotlin_bin")/.." && pwd)
coroutines=${COROUTINES_JAR:-"$kotlin_home/lib/kotlinx-coroutines-core-jvm.jar"}
[[ -f "$coroutines" ]] || { echo 'Set COROUTINES_JAR to kotlinx-coroutines-core-jvm.jar' >&2; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer
kotlinc -nowarn -cp "$coroutines" scripts/session-controller-stubs/*.kt scripts/SessionControllerSmoke.kt \
    "$src/core/cellular/SignalFreshness.kt" "$src/core/traffic/BoundedTrafficQueries.kt" \
    "$src/core/net/NetworkConditionQueries.kt" \
    "$src/core/session/"{SessionController,SessionProgress,SessionNetworkGuard,SessionRegistrationRunner,SessionRuntimeChecks,SessionDraftReads,SessionSignalPolicy}.kt \
    -include-runtime -d "$tmp/controller.jar"
java -cp "$tmp/controller.jar:$coroutines" com.doxaiz.netoptimizer.core.session.SessionControllerSmokeKt
