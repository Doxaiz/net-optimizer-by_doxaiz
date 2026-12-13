#!/usr/bin/env python3
"""Best-effort evidence after a disposable emulator scenario fails, never a pass condition."""
import re
import subprocess

PACKAGE = "com.doxaiz.netoptimizer"
TIMEOUT_SECONDS = 8


def command(*args):
    try:
        result = subprocess.run(["adb", *args], stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                text=True, timeout=TIMEOUT_SECONDS, check=False)
    except (subprocess.TimeoutExpired, OSError) as error:
        return None, type(error).__name__
    if result.returncode != 0:
        return None, "adb exit " + str(result.returncode)
    return result.stdout, None


def summarize(kind, text):
    if kind == "pid":
        value = text.strip()
        return value if re.fullmatch(r"\d+(?:\s+\d+)*", value) else "not found or invalid"
    if kind == "activities":
        pattern = r"\b(?:mResumedActivity|topResumedActivity|mFocusedApp)\b"
    elif kind == "windows":
        pattern = r"\b(?:mCurrentFocus|mFocusedApp)\b"
    else:
        raise ValueError("unknown diagnostic")
    lines = [line.strip()[:500] for line in text.splitlines() if re.search(pattern, line)]
    return "\n".join(lines[:8]) if lines else "no matching focus fields"


def main():
    print("Foreground diagnostics after scenario failure (evidence only, not a diagnosis or success):")
    checks = [
        ("pid", ("shell", "pidof", PACKAGE)),
        ("activities", ("shell", "dumpsys", "activity", "activities")),
        ("windows", ("shell", "dumpsys", "window", "windows")),
    ]
    for kind, args in checks:
        output, error = command(*args)
        print(kind + ": " + ("unavailable (" + error + ")" if error else summarize(kind, output)))


if __name__ == "__main__":
    main()
