#!/usr/bin/env bash
# Print useful diagnostics as an Actions annotation when a Gradle build fails.
set -euo pipefail
log="${RUNNER_TEMP:-${TMPDIR:-/tmp}}/netoptimizer-gradle.log"
# Retry only the specific Maven Central 429 seen during test dependency metadata
# resolution. Compilation and test failures remain immediate failures.
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
for attempt in 1 2 3; do
  if gradle --no-daemon --console plain "$@" > "$log" 2>&1; then
    cat "$log"
    exit 0
  fi
  if [[ "$attempt" -lt 3 ]] && python3 "$script_dir/is-retryable-gradle-download.py" "$log"; then
    echo "Maven returned HTTP 429 during Android test dependency resolution (attempt $attempt of 3)."
    tail -30 "$log"
    delay=$((attempt * 15))
    echo "Retrying after ${delay}s; no compilation or test failure is being retried."
    sleep "$delay"
    continue
  fi
  tail -120 "$log"
  python3 - "$log" <<'PY'
from pathlib import Path
import re
import sys
s = Path(sys.argv[1]).read_text(errors="replace")
lines = s.splitlines()
important = [line for line in lines if re.search(r'(^e:| error:|error\[|What went wrong|failed|^\* )', line, re.I)]
text = ('\n'.join(important[-35:]) + '\n' + '\n'.join(lines[-35:]))[-6500:]
print('::error::' + text.replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A'))
PY
  exit 1
done
