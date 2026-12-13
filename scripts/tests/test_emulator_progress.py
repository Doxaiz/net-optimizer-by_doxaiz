import importlib.util
from pathlib import Path
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("emulator_progress", ROOT / "scripts/report-emulator-progress.py")
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class EmulatorProgressTest(unittest.TestCase):
    def test_missing_progress_does_not_claim_a_cause(self):
        with tempfile.TemporaryDirectory() as tmp:
            text = MODULE.summary(Path(tmp))
            self.assertIn("may have failed", text)
            self.assertNotIn("system_server crashed", text)

    def test_recent_stages_are_bounded_and_annotation_escaped(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "events.tsv"
            path.write_text("".join(f"test-{i}\tOK\n" for i in range(30)) + "test-last\tinstrumentation\t1\n")
            text = MODULE.summary(Path(tmp))
            self.assertNotIn("test-0\t", text)
            self.assertIn("test-last\tinstrumentation\t1", text)
            self.assertIn("not a diagnosis", text)
            self.assertEqual("a%25%0D%0Ab", MODULE.escape("a%\r\nb"))


if __name__ == "__main__":
    unittest.main()
