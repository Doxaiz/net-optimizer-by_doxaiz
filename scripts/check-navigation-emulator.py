#!/usr/bin/env python3
"""Core navigation and offline feedback; destructive, disposable emulators only."""
import os
import re
import runpy
import sys
import time

if os.environ.get("AUDIT_DISPOSABLE_EMULATOR") != "yes" or len(sys.argv) != 2:
    raise SystemExit("Only use on a disposable emulator: app-apk")
shortcut_only = os.environ.get("NAV_SHORTCUT_ONLY") == "yes"
h = runpy.run_path("scripts/audit-release-emulator.py")
adb, install, start, tap, verify, alive = (h[k] for k in ("adb", "install", "start", "tap", "verify_screen", "alive"))


def report_exception(kind, value, tb):
    import traceback
    traceback.print_exception(kind, value, tb)
    try:
        visible = [(n.attrib.get("text"), n.attrib.get("bounds")) for n in h["nodes"]() if n.attrib.get("text")]
    except Exception:
        visible = []
    print("::error::" + (str(value) + "; visible=" + repr(visible)).replace("\n", " ")[:2500], flush=True)


sys.excepthook = report_exception
adb("uninstall", h["PACKAGE"], check=False)
adb("logcat", "-c")
try:
    install(sys.argv[1])
    if not shortcut_only:
        adb("shell", "svc", "wifi", "disable")
        adb("shell", "svc", "data", "disable")
        time.sleep(8)
    start()
    verify("Подготовим приложение")
    tap("Продолжить")
    verify("ГЛАВНАЯ")
    h["tap_scroll"]("Измерить скорость", "Главная")
    verify("УСЛОВИЯ СЕТИ ПО ДАННЫМ ANDROID")
    if any(n.attrib.get("text") == "Идёт тест" for n in h["nodes"]()):
        raise RuntimeError("The speed shortcut must not start a data-consuming test")
    tap("Главная")
    # At 200% text, the shortcut can be below the initial viewport.
    adb("shell", "settings", "put", "system", "font_scale", "2.0")
    time.sleep(3)
    h["tap_scroll"]("Измерить скорость", "Главная", .60, .25, max_scrolls=5)
    try:
        # Android 12 may expose an ellipsized heading at 200% font size.
        h["wait_node"]("УСЛОВИЯ", attempts=20, prefix=True)
        h["wait_node"]("Замеры: мобильная сеть", attempts=5)
    except RuntimeError:
        # Capture the actual failure state before restoring font scale in finally.
        visible = [(n.attrib.get("text"), n.attrib.get("bounds")) for n in h["nodes"]() if n.attrib.get("text")]
        print("::error::Large-font failure before cleanup: " + repr(visible)[:2000], flush=True)
        raise
    if any(n.attrib.get("text") == "Идёт тест" for n in h["nodes"]()):
        raise RuntimeError("The large-font shortcut must not start a speed test")
    adb("shell", "settings", "delete", "system", "font_scale")
    if shortcut_only:
        print("Speed shortcut works at normal and large font without starting a test")
        sys.exit(0)
    time.sleep(3)
    tap("Главная")
    h["tap_scroll"]("Проверить связь", "Главная")
    verify("Мобильная сеть недоступна для замера. При VPN проверка не запускается.")
    for label, header in [("Инструменты", "Диагностика сети"),
                          ("Трафик", "ТРАФИК · МОБИЛЬНАЯ СЕТЬ"),
                          ("Сессии", "История соединения"),
                          ("Настройки", "НАСТРОЙКИ"),
                          ("Главная", "ГЛАВНАЯ")]:
        tap(label)
        verify(header)
    # Exercise the actual session start and retry while networking is disabled.
    runpy.run_path("scripts/session-offline-check.py")["check_offline_session"](h)
    tap("Главная")
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(2)
    start()
    verify("ГЛАВНАЯ")
    alive()
    log = adb("logcat", "-d", "-s", "AndroidRuntime:E", check=False)
    if re.search(r"FATAL EXCEPTION[\s\S]{0,1500}Process: " + re.escape(h["PACKAGE"]) + r"\b", log):
        raise RuntimeError("App fatal exception in AndroidRuntime: " + log[-3000:])
    print("Fresh onboarding, offline feedback, all tabs and return from background passed")
finally:
    adb("shell", "settings", "delete", "system", "font_scale", check=False)
    adb("shell", "svc", "data", "enable", check=False)
    adb("shell", "svc", "wifi", "enable", check=False)
