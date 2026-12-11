#!/usr/bin/env bash
set -euo pipefail
adb shell wm size 1080x2400
adb shell wm density 420
export AUDIT_DISPOSABLE_EMULATOR=yes
# Bound each scenario independently and identify a stuck stage in CI logs.
# The outer emulator job still has its own total time limit.
run_scenario() {
    local name="$1"
    shift
    echo "::group::Manual check: $name"
    local status=0
    timeout --foreground --kill-after=10s 12m "$@" || status=$?
    echo "::endgroup::"
    if (( status != 0 )); then
        echo "::error::Manual check '$name' failed or timed out (exit $status)."
        return "$status"
    fi
}
run_scenario shortcut env NAV_SHORTCUT_ONLY=yes python3 scripts/check-navigation-emulator.py app/build/outputs/apk/debug/app-debug.apk
run_scenario network-conditions python3 scripts/check-network-conditions-emulator.py app/build/outputs/apk/debug/app-debug.apk
run_scenario mobile-load python3 scripts/check-mobile-load-emulator.py app/build/outputs/apk/debug/app-debug.apk
run_scenario comparison-endpoint python3 scripts/check-comparison-endpoint-emulator.py app/build/outputs/apk/debug/app-debug.apk
run_scenario manual-optimization python3 scripts/check-manual-optimization-emulator.py app/build/outputs/apk/debug/app-debug.apk
run_scenario manual-app python3 scripts/check-manual-app-emulator.py app/build/outputs/apk/debug/app-debug.apk "$RUNNER_TEMP/netopt-fixture/fixture.apk"
run_scenario offline-navigation python3 scripts/check-navigation-emulator.py app/build/outputs/apk/debug/app-debug.apk
