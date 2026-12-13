"""Exercise runner failure propagation without Android or network access."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


class ManualCheckRunnerTest(unittest.TestCase):
    def run_runner(self, fail_at=None, with_diagnostics=False):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / 'adb').write_text('#!/bin/sh\n[ "$1" != logcat ] || echo "mock emulator event"\nexit 0\n')
            (root / 'timeout').write_text('''#!/bin/sh
while [ "${1#--}" != "$1" ]; do shift; done
shift
case "$*" in
  adb\ *) exec "$@" ;;
  *"$FAIL_AT"*) [ -n "$FAIL_AT" ] && exit 124 ;;
esac
exit 0
''')
            for name in ('adb', 'timeout'):
                (root / name).chmod(0o755)
            env = os.environ.copy()
            env.update(PATH=f'{tmp}:' + env['PATH'], RUNNER_TEMP=tmp, FAIL_AT=fail_at or '')
            result = subprocess.run(['bash', 'scripts/run-manual-checks.sh'], env=env,
                                    text=True, capture_output=True, timeout=5)
            logs_dir = root / 'netoptimizer-manual-diagnostics'
            logs = {p.name: p.read_text() for p in logs_dir.iterdir()} if logs_dir.exists() else {}
            return (result, logs) if with_diagnostics else result

    def test_all_scenarios_run_when_successful(self):
        result = self.run_runner()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(7, result.stdout.count('::group::Manual check:'))
        self.assertIn('Manual check: offline-navigation', result.stdout)

    def test_failure_collects_bounded_diagnostics_without_hiding_status(self):
        result, logs = self.run_runner('check-mobile-load-emulator.py', with_diagnostics=True)
        self.assertEqual(124, result.returncode)
        self.assertIn('mobile-load.log', logs)
        self.assertIn('mock emulator event', logs['mobile-load.log'])
        self.assertIn('Foreground diagnostics after scenario failure', logs['mobile-load.log'])
        self.assertIn('not a diagnosis or success', logs['mobile-load.log'])
        self.assertIn('not a diagnosis', result.stdout)

    def test_timeout_stops_following_checks_and_identifies_scenario(self):
        result = self.run_runner('check-mobile-load-emulator.py')
        self.assertEqual(124, result.returncode)
        self.assertIn("Manual check 'mobile-load' failed or timed out (exit 124)", result.stdout)
        self.assertNotIn('Manual check: comparison-endpoint', result.stdout)


if __name__ == '__main__':
    unittest.main()
