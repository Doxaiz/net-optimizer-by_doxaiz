#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/net
kotlinc "$src/"{SpeedTestMode,SpeedTestPlan,SpeedDiagnostics,SpeedQuickAdvice,LoadedLatency,NativeMeasurements,TcpProbeSummary}.kt scripts/SpeedQuickAdviceSmoke.kt -include-runtime -d "$tmp/advice.jar"
java -jar "$tmp/advice.jar"
