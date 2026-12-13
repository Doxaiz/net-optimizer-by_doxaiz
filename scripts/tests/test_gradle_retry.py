import importlib.util
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("gradle_retry", ROOT / "scripts/is-retryable-gradle-download.py")
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)

RATE_LIMIT = """> Task :app:checkDebugAndroidTestAarMetadata FAILED
Execution failed for task ':app:checkDebugAndroidTestAarMetadata'.
Could not resolve org.example:library:1.
Received status code 429 from server: Too Many Requests
"""


class GradleRetryTest(unittest.TestCase):
    def test_only_known_http_429_is_retryable(self):
        self.assertTrue(MODULE.retryable(RATE_LIMIT))
        self.assertFalse(MODULE.retryable(RATE_LIMIT.replace("429", "500")))
        self.assertFalse(MODULE.retryable(RATE_LIMIT.replace("Could not resolve", "Could not compile")))
        self.assertFalse(MODULE.retryable(RATE_LIMIT.replace("checkDebugAndroidTestAarMetadata", "testReleaseUnitTest")))
        self.assertFalse(MODULE.retryable(RATE_LIMIT + "\n> Task :app:testReleaseUnitTest FAILED\nExecution failed for task ':app:testReleaseUnitTest'.\n"))
        self.assertFalse(MODULE.retryable("Received status code 429 from server\nCould not resolve"))
        self.assertFalse(MODULE.retryable(RATE_LIMIT + "\ne: compilation error\n"))
        self.assertFalse(MODULE.retryable(RATE_LIMIT + "\nThere were failing tests\n"))

    def run_fake(self, failures, fail_text):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "failure.log").write_text(fail_text)
            gradle = root / "gradle"
            gradle.write_text('''#!/usr/bin/env bash
set -euo pipefail
n=0; [[ ! -f "$STATE" ]] || n=$(cat "$STATE")
n=$((n + 1)); printf '%s' "$n" > "$STATE"
if (( n <= FAILURES )); then cat "$FAIL_LOG"; exit 1; fi
printf 'BUILD SUCCESSFUL\\n'
''')
            gradle.chmod(0o755)
            sleeper = root / "sleep"
            sleeper.write_text('#!/usr/bin/env bash\nprintf "%s\\n" "$1" >> "$SLEEPS"\n')
            sleeper.chmod(0o755)
            env = dict(os.environ, PATH=f"{root}:{os.environ['PATH']}", STATE=str(root / "state"),
                       SLEEPS=str(root / "sleeps"), FAIL_LOG=str(root / "failure.log"),
                       FAILURES=str(failures), RUNNER_TEMP=str(root))
            result = subprocess.run(["bash", str(ROOT / "scripts/run-ci-gradle.sh"), "assembleDebugAndroidTest"],
                                    env=env, text=True, capture_output=True, timeout=10)
            count = int((root / "state").read_text())
            delays = (root / "sleeps").read_text().splitlines() if (root / "sleeps").exists() else []
            return result, count, delays

    def test_transient_rate_limit_retries_then_succeeds(self):
        result, count, delays = self.run_fake(2, RATE_LIMIT)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual(count, 3)
        self.assertEqual(delays, ["15", "30"])
        self.assertIn("BUILD SUCCESSFUL", result.stdout)

    def test_persistent_rate_limit_fails_after_three_attempts(self):
        result, count, delays = self.run_fake(5, RATE_LIMIT)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(count, 3)
        self.assertEqual(delays, ["15", "30"])
        self.assertIn("::error::", result.stdout)

    def test_non_network_or_mixed_failure_is_not_retried(self):
        mixed = RATE_LIMIT + "\n> Task :app:testReleaseUnitTest FAILED\nExecution failed for task ':app:testReleaseUnitTest'.\n"
        for failure in (mixed, "e: Kotlin compile error\n", RATE_LIMIT.replace("429", "500")):
            with self.subTest(failure=failure):
                result, count, delays = self.run_fake(1, failure)
                self.assertNotEqual(result.returncode, 0)
                self.assertEqual(count, 1)
                self.assertEqual(delays, [])
                self.assertIn("::error::", result.stdout)


if __name__ == "__main__":
    unittest.main()
