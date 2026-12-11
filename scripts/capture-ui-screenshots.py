#!/usr/bin/env python3
"""Capture screenshots of main screens on a disposable emulator for visual review."""
import os
import runpy
import subprocess
import sys
import time

if os.environ.get("AUDIT_DISPOSABLE_EMULATOR") != "yes" or len(sys.argv) != 2:
    raise SystemExit("Only use on a disposable emulator: app-apk")
h = runpy.run_path("scripts/audit-release-emulator.py")
adb, install, start, tap = h["adb"], h["install"], h["start"], h["tap"]

OUT = os.environ.get("SHOT_DIR", "screenshots")
os.makedirs(OUT, exist_ok=True)


def shot(name):
    path = os.path.join(OUT, name + ".png")
    with open(path, "wb") as fh:
        fh.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=subprocess.PIPE, check=True).stdout)
    print("saved", path, flush=True)


adb("uninstall", h["PACKAGE"], check=False)
try:
    install(sys.argv[1])
    adb("shell", "svc", "data", "enable")
    start()
    time.sleep(2)
    shot("01-onboarding")
    tap("Продолжить")
    time.sleep(2)
    shot("02-home")
    tap("Инструменты")
    time.sleep(3)
    shot("03-tools")
    for i in range(1, 3):
        adb("shell", "input", "swipe", "540", "1500", "540", "600", "900")
        time.sleep(2)
        shot("04-tools-scroll-%d" % i)
    tap("Замеры")
    time.sleep(3)
    shot("05-tools-tests")
    for i in range(1, 4):
        adb("shell", "input", "swipe", "540", "1500", "540", "600", "900")
        time.sleep(2)
        shot("05-tools-tests-scroll-%d" % i)
    # Additional tools are hidden by default. Capture them explicitly rather than
    # mistaking repeated bottom-of-list screenshots for coverage of expert content.
    tap("Показать дополнительные инструменты")
    time.sleep(2)
    shot("05-expert-tests")
    for i in range(1, 4):
        adb("shell", "input", "swipe", "540", "1500", "540", "600", "900")
        time.sleep(2)
        shot("05-expert-tests-scroll-%d" % i)
    tap("DNS")
    time.sleep(3)
    shot("05-expert-dns")
    adb("shell", "input", "swipe", "540", "1500", "540", "600", "900")
    time.sleep(2)
    shot("05-expert-dns-scroll")
    tap("Скрыть дополнительные инструменты")
    tap("Трафик")
    time.sleep(3)
    shot("06-traffic")
    for _ in range(2):
        adb("shell", "input", "swipe", "540", "1500", "540", "600", "900")
        time.sleep(1)
    time.sleep(1)
    shot("07-traffic-history")
    tap("Сессии")
    time.sleep(3)
    shot("08-sessions")
    tap("Настройки")
    time.sleep(3)
    shot("09-settings")

    # Review accessibility at an enlarged Android font scale on the same disposable emulator.
    adb("shell", "settings", "put", "system", "font_scale", "1.5")
    tap("Главная")
    time.sleep(3)
    shot("10-large-font-home")
    tap("Инструменты")
    time.sleep(3)
    shot("11-large-font-tools")
    tap("Трафик")
    time.sleep(3)
    shot("12-large-font-traffic")

    # Android supports larger text as well; keep this separate from the 150% review.
    adb("shell", "settings", "put", "system", "font_scale", "2.0")
    tap("Главная")
    time.sleep(3)
    shot("13-max-font-home")
    tap("Трафик")
    time.sleep(3)
    shot("14-max-font-traffic")
    tap("Инструменты")
    time.sleep(3)
    shot("17-max-font-tools")
    tap("Замеры")
    time.sleep(2)
    adb("shell", "input", "swipe", "540", "1650", "540", "750", "900")
    time.sleep(1)
    adb("shell", "input", "swipe", "540", "1650", "540", "950", "900")
    time.sleep(2)
    shot("18-max-font-speed")

    # A second viewport approximates one 720x1600 / 262-dpi phone variant.
    # This checks layout only, not the vendor firmware or a real Infinix modem.
    adb("shell", "settings", "put", "system", "font_scale", "1.0")
    adb("shell", "wm", "size", "720x1600")
    adb("shell", "wm", "density", "262")
    time.sleep(3)
    tap("Главная")
    time.sleep(3)
    shot("15-720p-home")
    tap("Трафик")
    time.sleep(3)
    shot("16-720p-traffic")
    tap("Инструменты")
    tap("Замеры")
    adb("shell", "input", "swipe", "360", "1200", "360", "600", "900")
    time.sleep(2)
    shot("19-720p-speed")
finally:
    adb("shell", "settings", "delete", "system", "font_scale", check=False)
    adb("shell", "wm", "size", "reset", check=False)
    adb("shell", "wm", "density", "reset", check=False)
