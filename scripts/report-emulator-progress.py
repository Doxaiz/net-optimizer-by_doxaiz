#!/usr/bin/env python3
"""Surface recent test progress when the emulator stops outside a test runner."""
from pathlib import Path
import sys


def summary(directory: Path) -> str:
    events = directory / "events.tsv"
    if not events.is_file():
        return "No instrumentation stage was recorded; emulator startup or setup may have failed."
    try:
        lines = events.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return "Instrumentation progress could not be read."
    if not lines:
        return "Instrumentation progress was empty."
    return "Latest instrumentation stages (not a diagnosis):\n" + "\n".join(lines[-16:])[-5000:]


def escape(value: str) -> str:
    return value.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit(2)
    print("::warning::" + escape(summary(Path(sys.argv[1]))))
