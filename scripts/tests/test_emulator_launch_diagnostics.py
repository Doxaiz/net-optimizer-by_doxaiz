import importlib.util
import subprocess
import unittest
from types import SimpleNamespace
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("launch_diagnostics", "scripts/emulator-launch-diagnostics.py")
diagnostics = importlib.util.module_from_spec(spec)
spec.loader.exec_module(diagnostics)


class LaunchDiagnosticsTest(unittest.TestCase):
    def test_bounded_adb_and_failed_command(self):
        with patch.object(diagnostics.subprocess, "run", return_value=SimpleNamespace(returncode=3, stdout="private")) as run:
            self.assertEqual((None, "adb exit 3"), diagnostics.command("shell", "pidof", diagnostics.PACKAGE))
        self.assertEqual(diagnostics.TIMEOUT_SECONDS, run.call_args.kwargs["timeout"])
        self.assertFalse(run.call_args.kwargs["check"])

    def test_timeout_is_reported_without_raising(self):
        with patch.object(diagnostics.subprocess, "run", side_effect=subprocess.TimeoutExpired("adb", 8)):
            self.assertEqual((None, "TimeoutExpired"), diagnostics.command("shell", "pidof", diagnostics.PACKAGE))

    def test_only_focus_fields_are_surfaced(self):
        text = "secret unrelated data\n mResumedActivity: foo/.Activity\nmore unrelated\n topResumedActivity=bar/.Other\n"
        self.assertEqual("mResumedActivity: foo/.Activity\ntopResumedActivity=bar/.Other", diagnostics.summarize("activities", text))
        self.assertEqual("no matching focus fields", diagnostics.summarize("windows", text))
        self.assertEqual("mCurrentFocus=Window{example}", diagnostics.summarize("windows", "hidden\n mCurrentFocus=Window{example}\n"))

    def test_pid_and_output_bounds(self):
        self.assertEqual("123 456", diagnostics.summarize("pid", "123 456\n"))
        self.assertEqual("not found or invalid", diagnostics.summarize("pid", "not a pid"))
        self.assertEqual(8, len(diagnostics.summarize("activities", ("mResumedActivity=" + "x" * 1000 + "\n") * 20).splitlines()))
        self.assertLessEqual(len(diagnostics.summarize("activities", "mResumedActivity=" + "x" * 1000)), 500)

    def test_diagnostics_continue_after_failure(self):
        with patch.object(diagnostics, "command", side_effect=[(None, "TimeoutExpired"), ("mResumedActivity=x", None), ("", None)]) as run, \
             patch("builtins.print") as output:
            diagnostics.main()
        self.assertEqual(3, run.call_count)
        self.assertIn("evidence only", output.call_args_list[0].args[0])
        self.assertIn("TimeoutExpired", output.call_args_list[1].args[0])
        self.assertIn("mResumedActivity=x", output.call_args_list[2].args[0])


if __name__ == "__main__":
    unittest.main()
