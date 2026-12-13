#!/usr/bin/env bash
# Pure JVM wording check. The unit tests use the real application types.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc scripts/load-probe-stubs/ProbeTypes.kt \
    app/src/main/java/com/doxaiz/netoptimizer/core/traffic/LoadProbeMessages.kt \
    scripts/LoadProbeMessagesSmoke.kt -include-runtime -d "$tmp/messages.jar"
java -jar "$tmp/messages.jar"
