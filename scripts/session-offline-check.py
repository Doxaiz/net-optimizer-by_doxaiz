"""Verify the real session start path on a disposable emulator with networking already disabled."""


def check_offline_session(helpers):
    tap = helpers["tap"]
    verify = helpers["verify_screen"]
    tap("Сессии")
    verify("История соединения")
    for _ in range(2):
        helpers["tap_scroll"]("Начать сессию", "Сессии")
        verify("Подключите мобильный интернет.")
        verify("РУЧНАЯ СЕССИЯ")
    print("Session start twice without network gives an actionable error and returns to idle")
