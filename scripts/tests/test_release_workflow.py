"""Offline checks for the release gates; not a substitute for signing or emulator tests."""
from pathlib import Path
import re
import unittest


class ReleaseWorkflowTest(unittest.TestCase):
    def setUp(self):
        self.publish = Path('.github/workflows/publish-release.yml').read_text(encoding='utf-8')
        self.build = Path('.github/workflows/build-apk.yml').read_text(encoding='utf-8')
        self.gradle = Path('app/build.gradle.kts').read_text(encoding='utf-8')
        self.audit = Path('AUDIT.md').read_text(encoding='utf-8')

    def test_previous_apk_checksum_matches_audit(self):
        expected = re.search(r'Релиз 1\.0\.12.*?SHA-256 `([0-9a-f]{64})`', self.audit)
        self.assertIsNotNone(expected)
        self.assertIn(expected.group(1), self.publish)

    def test_version_and_package_are_verified_before_publication(self):
        self.assertIn('versionCode = 26', self.gradle)
        self.assertIn('versionName = "1.0.13"', self.gradle)
        for check in ('versionCode = 26', 'versionName = "1.0.13"',
                      'com.doxaiz.netoptimizer', 'check-apk-surface.py', 'check-native-apk.py',
                      'apksigner', 'diff -u', 'check-release-upgrade-emulator.py'):
            self.assertIn(check, self.publish)
            self.assertLess(self.publish.index(check), self.publish.index('gh release create v1.0.13'))

    def test_publication_is_explicit_and_draft_is_verified_before_publish(self):
        self.assertIn("github.event_name == 'workflow_dispatch' && inputs.publish_release", self.build)
        self.assertIn('default: false', self.build)
        create = self.publish.index('gh release create v1.0.13')
        download = self.publish.index('gh release download v1.0.13', create)
        verify = self.publish.index('sha256sum --check', download)
        publish = self.publish.index('gh release edit v1.0.13 --draft=false', verify)
        self.assertIn('--draft', self.publish[create:download])
        self.assertLess(create, download)
        self.assertLess(download, verify)
        self.assertLess(verify, publish)

    def test_signing_exposure_is_disclosed_without_leaking_secret_values(self):
        self.assertIn('считается скомпрометированным', self.publish)
        self.assertIn("trap 'rm -f \"$ANDROID_KEYSTORE_PATH\"' EXIT", self.publish)
        self.assertIn('secrets.ANDROID_KEYSTORE_BASE64', self.publish)


if __name__ == '__main__':
    unittest.main()
