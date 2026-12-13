import os
import pathlib
import subprocess
import tempfile
import unittest


class RustInstrumentationRunnerTest(unittest.TestCase):
    def run_script(self, result, page_size="16384", expected="16384", test_class="org.example.Test", fail_step=""):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            adb = root / "adb"
            adb.write_text("""#!/usr/bin/env bash
if [[ "$1 $2 $3" == "shell getconf PAGE_SIZE" ]]; then
  if [[ "$FAKE_FAIL_STEP" == "page-size" ]]; then echo 'mock adb unavailable' >&2; exit 42; fi
  echo "$FAKE_PAGE_SIZE"
elif [[ "$1" == "install" && "$*" == *"androidTest"* && "$FAKE_FAIL_STEP" == "install-test" ]]; then
  echo 'mock installation failure' >&2
  exit 17
elif [[ "$1 $2 $3" == "shell am instrument" ]]; then
  if [[ "$FAKE_FAIL_STEP" == "instrumentation" ]]; then echo 'simulated timeout'; exit 124; fi
  printf '%s\\n' "$FAKE_RESULT"
elif [[ "$1" == "logcat" ]]; then
  echo 'mock crash information'
fi
""", encoding="utf-8")
            adb.chmod(0o755)
            env = dict(os.environ, PATH=f"{root}{os.pathsep}{os.environ.get('PATH', '')}",
                       RUNNER_TEMP=str(root), FAKE_RESULT=result, FAKE_PAGE_SIZE=page_size, FAKE_FAIL_STEP=fail_step)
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
        self.assertIn("org.example.Test.log.page-size", logs)
        self.assertIn("page-size-mismatch", logs["events.tsv"])
        self.assertNotIn("org.example.Test.log.install-app", logs)

    def test_page_size_failure_is_annotated_and_instrumentation_never_runs(self):
        process, logs = self.run_script("OK (3 tests)", fail_step="page-size")
        self.assertNotEqual(0, process.returncode)
        self.assertIn("page-size (status 42)", process.stdout)
        self.assertIn("mock adb unavailable", logs["org.example.Test.log.page-size"])
        self.assertIn("page-size\t42", logs["events.tsv"])
        self.assertNotIn("org.example.Test.log.clean", logs)

    def test_timed_out_instrumentation_is_never_accepted_as_success(self):
        process, logs = self.run_script("OK (3 tests)", fail_step="instrumentation")
        self.assertNotEqual(0, process.returncode)
        self.assertIn("instrumentation (status 124)", process.stdout)
        self.assertIn("simulated timeout", logs["org.example.Test.log.clean"])
        self.assertIn("instrumentation\t124", logs["events.tsv"])

    def test_failed_install_has_per_class_stage_and_preserves_diagnostics(self):
        process, logs = self.run_script("OK (3 tests)", fail_step="install-test")
        self.assertNotEqual(0, process.returncode)
        self.assertIn("install-test (status 17)", process.stdout)
        self.assertIn("mock installation failure", logs["org.example.Test.log.install-test"])
        self.assertIn("install-test\t17", logs["events.tsv"])
        self.assertIn("mock crash information", logs["org.example.Test.log.crash"])
        self.assertNotIn("org.example.Test.log.clean", logs)


if __name__ == "__main__":
    unittest.main()
