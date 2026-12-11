import importlib.util
import subprocess
import unittest
from types import SimpleNamespace
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("audit_emulator", "scripts/audit-release-emulator.py")
audit = importlib.util.module_from_spec(spec)
spec.loader.exec_module(audit)


def node(**attrs):
    return SimpleNamespace(attrib=attrs)


class AdbTimeoutTest(unittest.TestCase):
    def test_adb_has_a_bounded_wait(self):
        with patch.object(audit.subprocess, "run", return_value=SimpleNamespace(stdout="ok")) as run:
            self.assertEqual("ok", audit.adb("shell", "pidof", "example"))
        self.assertEqual(audit.ADB_TIMEOUT_SECONDS, run.call_args.kwargs["timeout"])

    def test_timeout_fails_even_when_exit_status_check_is_disabled(self):
        error = subprocess.TimeoutExpired(["adb"], audit.ADB_TIMEOUT_SECONDS)
        with patch.object(audit.subprocess, "run", side_effect=error):
            with self.assertRaisesRegex(RuntimeError, "adb shell pidof timed out"):
                audit.adb("shell", "pidof", "example", check=False)


class RestoreGlobalSettingTest(unittest.TestCase):
    def test_restores_existing_value(self):
        with patch.object(audit, "adb") as adb:
            audit.restore_global_setting("captive_portal_mode", "2")
        adb.assert_called_once_with("shell", "settings", "put", "global", "captive_portal_mode", "2", check=False)

    def test_deletes_originally_absent_setting(self):
        with patch.object(audit, "adb") as adb:
            audit.restore_global_setting("captive_portal_mode", "null")
        adb.assert_called_once_with("shell", "settings", "delete", "global", "captive_portal_mode", check=False)

    def test_does_not_touch_unknown_original_setting(self):
        with patch.object(audit, "adb") as adb:
            audit.restore_global_setting("captive_portal_mode", None)
        adb.assert_not_called()


class ScrollToActionTest(unittest.TestCase):
    def test_visible_action_does_not_scroll(self):
        with patch.object(audit, "tap") as tap, patch.object(audit, "adb") as adb:
            audit.tap_scroll("action", "home")
        tap.assert_called_once_with("action")
        adb.assert_not_called()

    def test_scrolls_to_action(self):
        screen = [node(text="home"), node(bounds="[0,0][640,1280]")]
        with patch.object(audit, "tap", side_effect=[RuntimeError("UI element not found: action"), None]) as tap, \
             patch.object(audit, "nodes", return_value=iter(screen)), \
             patch.object(audit, "adb") as adb, patch.object(audit.time, "sleep"):
            audit.tap_scroll("action", "home")
        self.assertEqual(tap.call_count, 2)
        adb.assert_called_once_with("shell", "input", "swipe", "320", "960", "320", "576", "500")

    def test_large_font_can_scroll_from_inside_content(self):
        screen = [node(text="home"), node(bounds="[0,0][640,1280]")]
        with patch.object(audit, "tap", side_effect=[RuntimeError("UI element not found: action"), None]), \
             patch.object(audit, "nodes", return_value=iter(screen)), \
             patch.object(audit, "adb") as adb, patch.object(audit.time, "sleep"):
            audit.tap_scroll("action", "home", .60, .25)
        adb.assert_called_once_with("shell", "input", "swipe", "320", "768", "320", "320", "500")

    def test_more_scrolls_can_be_requested_for_large_content(self):
        screen = [node(text="home"), node(bounds="[0,0][640,1280]")]
        missing = RuntimeError("UI element not found: action")
        with patch.object(audit, "tap", side_effect=[missing, missing, missing, None]), \
             patch.object(audit, "nodes", side_effect=lambda: iter(screen)), \
             patch.object(audit, "adb") as adb, patch.object(audit.time, "sleep"):
            audit.tap_scroll("action", "home", .60, .25, max_scrolls=5)
        self.assertEqual(adb.call_count, 3)

    def test_missing_anchor_does_not_scroll(self):
        with patch.object(audit, "tap", side_effect=RuntimeError("UI element not found: action")), \
             patch.object(audit, "nodes", return_value=iter([node(text="other")])), \
             patch.object(audit, "adb") as adb:
            with self.assertRaisesRegex(RuntimeError, "UI element not found"):
                audit.tap_scroll("action", "home")
        adb.assert_not_called()

    def test_missing_action_remains_a_failure(self):
        screen = [node(text="home"), node(bounds="[0,0][640,1280]")]
        with patch.object(audit, "tap", side_effect=RuntimeError("UI element not found: action")), \
             patch.object(audit, "nodes", side_effect=lambda: iter(screen)), \
             patch.object(audit, "adb") as adb, patch.object(audit.time, "sleep"):
            with self.assertRaisesRegex(RuntimeError, "UI element not found"):
                audit.tap_scroll("action", "home")
        self.assertEqual(adb.call_count, 2)


class WaitForNodeTest(unittest.TestCase):
    def test_prefix_accepts_ellipsized_heading_at_large_font(self):
        screen = [node(text="УСЛОВИЯ СЕТИ…", bounds="[20,30][200,100]")]
        with patch.object(audit, "nodes", return_value=iter(screen)):
            self.assertEqual((110, 65), audit.wait_node("УСЛОВИЯ", attempts=1, prefix=True))

    def test_exact_match_remains_default(self):
        screen = [node(text="action more", bounds="[20,30][200,100]")]
        with patch.object(audit, "nodes", return_value=iter(screen)), \
             patch.object(audit, "alive"), patch.object(audit.time, "sleep"):
            with self.assertRaisesRegex(RuntimeError, "UI element not found"):
                audit.wait_node("action", attempts=1)


class DialogScrollTest(unittest.TestCase):
    def test_scroll_starts_inside_dialog_content(self):
        row = node(text="pin", bounds="[100,400][500,460]")
        with patch.object(audit, "tap", side_effect=[RuntimeError("UI element not found: compare"), None]), \
             patch.object(audit, "nodes", return_value=iter([row])), \
             patch.object(audit, "adb") as adb, patch.object(audit.time, "sleep"):
            audit.tap_dialog_scroll("compare", "pin")
        adb.assert_called_once_with("shell", "input", "swipe", "300", "430", "300", "310", "500")

    def test_missing_anchor_does_not_hide_failure(self):
        with patch.object(audit, "tap", side_effect=RuntimeError("UI element not found: compare")), \
             patch.object(audit, "nodes", return_value=iter([])), patch.object(audit, "adb") as adb:
            with self.assertRaisesRegex(RuntimeError, "UI element not found"):
                audit.tap_dialog_scroll("compare", "pin")
        adb.assert_not_called()


if __name__ == "__main__":
    unittest.main()
