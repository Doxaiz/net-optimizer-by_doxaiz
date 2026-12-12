#!/usr/bin/env bash
# Simulated registration failures, without Android or a mobile connection.
set -euo pipefail
cd "$(dirname "$0")/.."
compiler=$(readlink -f "$(command -v kotlinc)")
coroutines=${COROUTINES_JAR:-"$(dirname "$(dirname "$compiler")")/lib/kotlinx-coroutines-core-jvm.jar"}
[[ -f "$coroutines" ]] || { echo 'Set COROUTINES_JAR to kotlinx-coroutines-core-jvm.jar' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc -cp "$coroutines" app/src/main/java/com/doxaiz/netoptimizer/core/traffic/MobileRateRegistration.kt \
    scripts/MobileRateRegistrationSmoke.kt -include-runtime -d "$tmp/mobile-rate-registration.jar"
java -cp "$tmp/mobile-rate-registration.jar:$coroutines" com.doxaiz.netoptimizer.core.traffic.MobileRateRegistrationSmokeKt
