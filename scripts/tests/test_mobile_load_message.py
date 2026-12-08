import ast
import pathlib
import re
import unittest


class MobileLoadMessageTest(unittest.TestCase):
    def test_offline_message_matches_emulator_scenario(self):
        source = pathlib.Path("scripts/check-mobile-load-emulator.py").read_text(encoding="utf-8")
        tree = ast.parse(source)
        constants = {
            target.id: node.value.value
            for node in tree.body if isinstance(node, ast.Assign) and isinstance(node.value, ast.Constant)
            for target in node.targets if isinstance(target, ast.Name)
        }
        screen = pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/ui/traffic/TrafficScreen.kt").read_text(encoding="utf-8")
        match = re.search(r'MobileLoadFailure\.NO_MOBILE\s*->\s*"([^"\n]+)"', screen)
        self.assertIsNotNone(match, "Offline message not found in the screen")
        self.assertEqual(match.group(1), constants["NO_MOBILE_MESSAGE"])


if __name__ == "__main__":
    unittest.main()
