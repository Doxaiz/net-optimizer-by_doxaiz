"""Exercise runner failure propagation without Android or network access."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


class ManualCheckRunnerTest(unittest.TestCase):
    def run_runner(self, fail_at=None):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / 'adb').write_text('#!/bin/sh\nexit 0\n')
            (root / 'timeout').write_text('''#!/bin/sh
shift 3
case "$*" in
  *"$FAIL_AT"*) [ -n "$FAIL_AT" ] && exit 124 ;;
esac
exit 0
''')
            for name in ('adb', 'timeout'):
                (root / name).chmod(0o755)
            env = os.environ.copy()
            env.update(PATH=f'{tmp}:' + env['PATH'], RUNNER_TEMP=tmp, FAIL_AT=fail_at or '')
            return subprocess.run(['bash', 'scripts/run-manual-checks.sh'], env=env,
                                  text=True, capture_output=True, timeout=5)

    def test_all_scenarios_run_when_successful(self):
        result = self.run_runner()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(7, result.stdout.count('::group::Manual check:'))
        self.assertIn('Manual check: offline-navigation', result.stdout)

    def test_timeout_stops_following_checks_and_identifies_scenario(self):
        result = self.run_runner('check-mobile-load-emulator.py')
        self.assertEqual(124, result.returncode)
        self.assertIn("Manual check 'mobile-load' failed or timed out (exit 124)", result.stdout)
        self.assertNotIn('Manual check: comparison-endpoint', result.stdout)


if __name__ == '__main__':
    unittest.main()
