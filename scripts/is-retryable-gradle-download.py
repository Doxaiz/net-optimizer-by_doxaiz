#!/usr/bin/env python3
"""Only retry the observed Maven 429 during Android-test metadata resolution."""
from pathlib import Path
import re
import sys


def retryable(log: str) -> bool:
    if "Received status code 429 from server" not in log or "Could not resolve" not in log:
        return False
    if re.search(r"(^e:|\bCompilation error\b|There were failing tests|\bAssertionError\b)", log, re.MULTILINE | re.IGNORECASE):
        return False
    failed = set(re.findall(r"^> Task (\S+) FAILED\s*$", log, re.MULTILINE))
    failures = set(re.findall(r"Execution failed for task '([^']+)'", log))
    expected = {":app:checkDebugAndroidTestAarMetadata"}
    # Do not retry compilation, tests, other tasks or ambiguous Gradle output.
    return failed == expected and failures == expected


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit(2)
    try:
        content = Path(sys.argv[1]).read_text(errors="replace")
    except OSError:
        raise SystemExit(2)
    raise SystemExit(0 if retryable(content) else 1)
