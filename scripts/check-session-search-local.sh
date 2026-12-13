#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc scripts/session-csv-stubs/SessionEntity.kt app/src/main/java/com/doxaiz/netoptimizer/core/session/SessionHistorySearch.kt \
    scripts/SessionSearchSmoke.kt -include-runtime -d "$tmp/search.jar"
java -jar "$tmp/search.jar"
