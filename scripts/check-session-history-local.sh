#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
kotlinc app/src/main/java/com/doxaiz/netoptimizer/core/session/{SessionInsights,SessionProgress,SessionLiveSummary}.kt scripts/SessionHistorySmoke.kt -include-runtime -d "$tmp/history.jar"
java -jar "$tmp/history.jar"
