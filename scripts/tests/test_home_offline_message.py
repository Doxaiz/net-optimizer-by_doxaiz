import pathlib
import re
import unittest


class OfflineMessageTest(unittest.TestCase):
    def test_emulator_checks_match_home_and_traffic_without_claiming_no_data_sim(self):
        home = pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/ui/home/HomeScreen.kt").read_text(encoding="utf-8")
        traffic = pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/core/traffic/LoadOptimizationController.kt").read_text(encoding="utf-8")
        expected = "Мобильная сеть недоступна для замера. При VPN проверка не запускается."
        self.assertRegex(home, r'errorText\s*=\s*"' + re.escape(expected) + '"')
        self.assertRegex(traffic, r'LoadState\(message\s*=\s*"' + re.escape(expected) + '"\)')
        for path in ("scripts/check-navigation-emulator.py", "scripts/check-usability-emulator.py"):
            self.assertIn('"' + expected + '"', pathlib.Path(path).read_text(encoding="utf-8"))
        shizuku = pathlib.Path("scripts/check-shizuku-emulator.py").read_text(encoding="utf-8")
        self.assertEqual(2, shizuku.count('"' + expected + ' Настройка не изменена."'))
        traffic_screen = pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/ui/traffic/TrafficScreen.kt").read_text(encoding="utf-8")
        self.assertIn('+ " Настройка не изменена."', traffic_screen)


if __name__ == "__main__":
    unittest.main()
