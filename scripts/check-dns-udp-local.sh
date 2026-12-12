#!/usr/bin/env bash
# Production DNS/UDP probe against an ephemeral loopback-only fake server.
# Requires JDK 17+ and kotlinc 1.9+; does not exercise Android Network.bindSocket.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v java >/dev/null || { echo 'JDK 17+ required' >&2; exit 1; }
command -v kotlinc >/dev/null || { echo 'Kotlin compiler 1.9+ required' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/dns
kotlinc "$src/DnsWire.kt" "$src/DnsUdpProbe.kt" scripts/DnsUdpSmoke.kt -include-runtime -d "$tmp/dns-smoke.jar"
java -jar "$tmp/dns-smoke.jar"
