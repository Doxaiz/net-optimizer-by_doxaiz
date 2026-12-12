#!/usr/bin/env bash
# Exercise production role aggregation with simulated system responses; no Android APIs.
# Requires JDK 17+ and kotlinc 1.9+.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/traffic
kotlinc "$src/ProtectedInputPackages.kt" scripts/ProtectedInputSmoke.kt -include-runtime -d "$tmp/input-protection.jar"
java -jar "$tmp/input-protection.jar"
