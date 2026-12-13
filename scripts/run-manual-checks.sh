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
        # Diagnostics only on disposable emulators; do not retry or alter the result.
        local log_dir="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/netoptimizer-manual-diagnostics"
        mkdir -p "$log_dir"
        {
            echo "Scenario: $name; exit status: $status"
            echo '--- Foreground snapshot (not a success condition) ---'
            python3 scripts/emulator-launch-diagnostics.py || true
            echo '--- Android crash buffer ---'
            timeout --kill-after=5s 15s adb logcat -b crash -d || true
            echo '--- Process death, kill and low-memory events ---'
            timeout --kill-after=5s 15s adb logcat -b events -d -s 'am_proc_died:I' 'am_kill:I' 'am_low_memory:I' '*:S' | tail -n 80 || true
        } > "$log_dir/$name.log" 2>&1
        python3 - "$log_dir/$name.log" <<'PYLOG'
from pathlib import Path
import sys
text = Path(sys.argv[1]).read_text(errors="replace")[-5000:]
print("::warning::Manual emulator diagnostics (not a diagnosis): " + text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A"))
PYLOG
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
