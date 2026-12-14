import runpy
import unittest
from unittest.mock import Mock

check = runpy.run_path("scripts/session-offline-check.py")["check_offline_session"]


class OfflineSessionCheckTest(unittest.TestCase):
    def test_checks_error_and_idle_on_both_attempts(self):
        h = {name: Mock() for name in ("tap", "tap_scroll", "verify_screen")}
        check(h)
        h["tap"].assert_called_once_with("Сессии")
        self.assertEqual(2, h["tap_scroll"].call_count)
        self.assertEqual(2, sum(call.args == ("Подключите мобильный интернет.",) for call in h["verify_screen"].call_args_list))
        self.assertEqual(2, sum(call.args == ("РУЧНАЯ СЕССИЯ",) for call in h["verify_screen"].call_args_list))

    def test_missing_error_does_not_count_as_success(self):
        h = {name: Mock() for name in ("tap", "tap_scroll", "verify_screen")}
        h["verify_screen"].side_effect = [None, RuntimeError("error not shown")]
        with self.assertRaisesRegex(RuntimeError, "error not shown"):
            check(h)
        self.assertEqual(1, h["tap_scroll"].call_count)


if __name__ == "__main__":
    unittest.main()
