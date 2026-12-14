import pathlib
import unittest


class RemovedIntegrationTest(unittest.TestCase):
    def test_app_and_build_do_not_reintroduce_privileged_integration(self):
        paths = [pathlib.Path("app/src/main/AndroidManifest.xml"), pathlib.Path("app/build.gradle.kts"),
                 pathlib.Path("gradle/libs.versions.toml"), *pathlib.Path("app/src/main/java").rglob("*.kt")]
        for path in paths:
            with self.subTest(path=path):
                self.assertNotIn("shizuku", path.read_text(encoding="utf-8").lower())

    def test_optimization_opens_android_settings_without_shell_commands(self):
        traffic = pathlib.Path("app/src/main/java/com/doxaiz/netoptimizer/ui/traffic/TrafficScreen.kt").read_text(encoding="utf-8")
        self.assertIn("startManualOptimization(compareManual)", traffic)
        self.assertIn("dataSaver.openSettings", traffic)
        self.assertNotIn("forceStopApp", traffic)
        self.assertNotIn("Остановить выбранные", traffic)


if __name__ == "__main__":
    unittest.main()
