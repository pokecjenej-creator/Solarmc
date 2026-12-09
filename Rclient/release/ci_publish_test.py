"""python -m unittest ci_publish_test (from Rclient/release)"""
import tempfile
import unittest
from pathlib import Path

from ci_publish import notes_for, plan


class NotesTest(unittest.TestCase):
    def test_version_section_first_then_unreleased(self):
        log = "# Solar\n\n## Unreleased\n\n- Soon\n\n## 1.0.44 (2026-12-10)\n\n### New\n- Presets\n* FPS\n\n## 1.0.43\n- Old\n"
        self.assertEqual(notes_for(log, "1.0.44"), "- Presets\n- FPS")
        self.assertEqual(notes_for(log, "1.0.45"), "- Soon")


class PlanTest(unittest.TestCase):
    def test_every_system_gets_its_own_update(self):
        with tempfile.TemporaryDirectory() as d:
            dist = Path(d)
            files = [
                "solar-client-windows/SolarClient_1.0.44_x64-setup.exe",
                "solar-client-windows/SolarClient_1.0.44_x64-setup.exe.sig",
                "solar-client-linux/solar-client_1.0.44_x86_64.AppImage",
                "solar-client-linux/solar-client_1.0.44_x86_64.AppImage.sig",
                "solar-client-linux/solar-client_1.0.44_amd64.deb",
                "solar-client-macos-aarch64-apple-darwin/Solar Client.app.tar.gz",
                "solar-client-macos-aarch64-apple-darwin/Solar Client.app.tar.gz.sig",
                "solar-client-macos-aarch64-apple-darwin/SolarClient-1.0.44-aarch64.dmg",
                "solar-client-macos-x86_64-apple-darwin/Solar Client.app.tar.gz",
                "solar-client-macos-x86_64-apple-darwin/SolarClient-1.0.44-x86_64.dmg",
            ]
            for f in files:
                (dist / f).parent.mkdir(parents=True, exist_ok=True)
                (dist / f).write_text("x")
            uploads, platforms = plan("1.0.44", dist)
            self.assertEqual(sorted(n for _, n in uploads), [
                "SolarClient-1.0.44-aarch64.app.tar.gz", "SolarClient-1.0.44-aarch64.dmg", "SolarClient-1.0.44-amd64.deb",
                "SolarClient-1.0.44-setup.exe", "SolarClient-1.0.44-x86_64.AppImage",
                "SolarClient-1.0.44-x86_64.app.tar.gz", "SolarClient-1.0.44-x86_64.dmg",
            ])
            self.assertEqual(sorted(platforms), ["linux-x86_64", "macos-aarch64", "macos-x86_64", "windows-x86_64"])
            self.assertEqual(platforms["macos-aarch64"][2], "app")
            # the Intel Mac build has no .sig here: the publish step refuses it
            self.assertFalse(platforms["macos-x86_64"][1].is_file())


if __name__ == "__main__":
    unittest.main()
