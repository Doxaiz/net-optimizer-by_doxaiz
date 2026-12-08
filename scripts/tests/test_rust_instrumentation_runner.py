import os
import pathlib
import subprocess
import tempfile
import unittest


class RustInstrumentationRunnerTest(unittest.TestCase):
    def run_script(self, result, page_size="16384", expected="16384", test_class="org.example.Test"):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            adb = root / "adb"
            adb.write_text("""#!/usr/bin/env bash
if [[ "$1 $2 $3" == "shell getconf PAGE_SIZE" ]]; then
  echo "$FAKE_PAGE_SIZE"
elif [[ "$1 $2 $3" == "shell am instrument" ]]; then
  printf '%s\\n' "$FAKE_RESULT"
elif [[ "$1" == "logcat" ]]; then
  echo 'mock crash information'
fi
""", encoding="utf-8")
            adb.chmod(0o755)
            env = dict(os.environ, PATH=f"{root}{os.pathsep}{os.environ.get('PATH', '')}",
                       RUNNER_TEMP=str(root), FAKE_RESULT=result, FAKE_PAGE_SIZE=page_size)
            process = subprocess.run(["bash", "scripts/run-rust-instrumentation.sh", test_class, expected],
                                     env=env, capture_output=True, text=True, timeout=10)
            logs = root / "netoptimizer-instrumentation"
            saved = {p.name: p.read_text(encoding="utf-8") for p in logs.iterdir()} if logs.exists() else {}
            return process, saved

    def test_success_requires_android_junit_confirmation_and_keeps_per_class_log(self):
        process, logs = self.run_script("OK (3 tests)")
        self.assertEqual(0, process.returncode, process.stdout + process.stderr)
        self.assertIn("org.example.Test.log.clean", logs)
        self.assertIn("OK (3 tests)", logs["org.example.Test.log.clean"])
        self.assertNotIn("org.example.Test.log.crash", logs)

    def test_aborted_instrumentation_is_failure_even_when_adb_exits_zero(self):
        process, logs = self.run_script("INSTRUMENTATION_ABORTED: System has crashed.")
        self.assertNotEqual(0, process.returncode)
        self.assertIn("Instrumentation failed", process.stdout)
        self.assertIn("mock crash information", logs["org.example.Test.log.crash"])
        self.assertIn("INSTRUMENTATION_ABORTED", logs["org.example.Test.log.clean"])

    def test_wrong_page_size_cannot_pass_or_begin_instrumentation(self):
        process, logs = self.run_script("OK (3 tests)", page_size="4096")
        self.assertNotEqual(0, process.returncode)
        self.assertIn("page size does not match", process.stderr)
        self.assertEqual({}, logs)


if __name__ == "__main__":
    unittest.main()
