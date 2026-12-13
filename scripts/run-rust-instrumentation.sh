#!/usr/bin/env bash
# Only run on a disposable emulator. These APKs use the debug signing identity.
set -euo pipefail

test_class=${1:-com.doxaiz.netoptimizer.core.net.NativeMeasurementsInstrumentedTest}
log_dir="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/netoptimizer-instrumentation"
mkdir -p "$log_dir"
safe_class=$(printf '%s' "$test_class" | tr -c 'A-Za-z0-9._-' '_')
log="$log_dir/$safe_class.log"
events="$log_dir/events.tsv"
printf '%s\t%s\n' "$safe_class" START >> "$events"

# Diagnostic collection is best effort, bounded, and only runs on disposable CI emulators.
report_failure() {
  local stage="$1" status="$2" detail="${3:-}"
  printf '%s\t%s\t%s\n' "$safe_class" "$stage" "$status" >> "$events"
  echo "::error::Android instrumentation failed for $safe_class at $stage (status $status). $detail"
  {
    echo "Test class: $safe_class; stage: $stage; status: $status"
    echo '--- Android crash buffer ---'
    timeout 15s adb logcat -b crash -d || true
    echo '--- Process termination and low-memory events ---'
    timeout 15s adb logcat -b events -d -s 'am_proc_died:I' 'am_kill:I' 'am_low_memory:I' '*:S' | tail -n 50 || true
    echo '--- Runtime and native crash messages ---'
    timeout 15s adb logcat -d 'AndroidRuntime:E' 'libc:F' 'DEBUG:F' 'ActivityManager:E' '*:S' || true
  } > "$log.crash" 2>&1
  python3 - "$log.crash" <<'PY'
from pathlib import Path
import sys
s = Path(sys.argv[1]).read_text(errors='replace')[-6000:]
print('::error::Android emulator crash log: ' + s.replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A'))
PY
}

run_step() {
  local stage="$1" limit="$2"
  shift 2
  local output="$log.$stage" status=0
  printf '%s\t%s\n' "$safe_class" "$stage" >> "$events"
  timeout --kill-after=5s "$limit" "$@" > "$output" 2>&1 || status=$?
  cat "$output"
  if (( status != 0 )); then
    report_failure "$stage" "$status"
    return "$status"
  fi
}

# A successful install alone does not establish the emulator's actual page size.
if [[ -n ${2:-} ]]; then
  run_step page-size 30s adb shell getconf PAGE_SIZE
  actual_page_size=$(tr -d '\r\n' < "$log.page-size")
  echo "Android page size: $actual_page_size bytes (expected $2)"
  if [[ "$actual_page_size" != "$2" ]]; then
    echo '::error::Emulator page size does not match the requested test image' >&2
    report_failure page-size-mismatch 1
    exit 1
  fi
fi
run_step install-app 90s adb install -r app/build/outputs/apk/debug/app-debug.apk
run_step install-test 90s adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

printf '%s\t%s\n' "$safe_class" instrumentation >> "$events"
status=0
timeout --kill-after=5s 180s adb shell am instrument -w -r -e class \
  "$test_class" \
  com.doxaiz.netoptimizer.test/androidx.test.runner.AndroidJUnitRunner > "$log" 2>&1 || status=$?
tr -d '\r' < "$log" > "$log.clean"
cat "$log.clean"
if [[ $status -ne 0 ]] || ! grep -Eq 'OK \([1-9][0-9]* tests?\)' "$log.clean"; then
  echo "::error::Instrumentation failed for $safe_class (adb status $status)"
  report_failure instrumentation "$status" "The test result was missing or unsuccessful."
  exit 1
fi
printf '%s\t%s\n' "$safe_class" OK >> "$events"
