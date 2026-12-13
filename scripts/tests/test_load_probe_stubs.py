import pathlib
import re
import unittest


class LoadProbeStubTest(unittest.TestCase):
    def test_jvm_stub_tracks_production_enums(self):
        stub = pathlib.Path("scripts/load-probe-stubs/ProbeTypes.kt").read_text(encoding="utf-8")
        production = (
            pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/core/net/PingTester.kt").read_text(encoding="utf-8")
            + "\n"
            + pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/core/net/PingResultValidity.kt").read_text(encoding="utf-8")
        )
        for name in ("PingStatus", "PingResultValidity"):
            pattern = rf"enum class {name}\s*\{{([^}}]+)\}}"
            expected = re.search(pattern, production)
            actual = re.search(pattern, stub)
            self.assertIsNotNone(expected, name)
            self.assertIsNotNone(actual, name)
            self.assertEqual(expected.group(1).split(), actual.group(1).split(), name)


if __name__ == "__main__":
    unittest.main()
