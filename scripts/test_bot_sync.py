#!/usr/bin/env python3
"""Unit tests for KeyScribe's free Wiki & Project sync bot scripts."""

import sys
import tempfile
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from bot_sync_project import (  # noqa: E402
    SEED_ROADMAP_ITEMS,
    build_tracking_issue_body,
    extract_referenced_issue_numbers,
    infer_form_factor_from_text,
    infer_subsystem_from_text,
    pick_best_option_id,
)
from bot_sync_wiki import (  # noqa: E402
    build_latest_updates_markdown,
    classify_commit_message,
    infer_subsystem_from_paths,
    sync_wiki_directory,
)


class BotSyncTests(unittest.TestCase):
    def test_classify_commit_message_separates_fixes_and_features(self) -> None:
        self.assertEqual(classify_commit_message("fix: resolve bluetooth HID disconnect"), "fix")
        self.assertEqual(classify_commit_message("Fixed CI GOOGLE_SERVICES_JSON check"), "fix")
        self.assertEqual(classify_commit_message("feat(remote): add dual-stick joypad mode"), "feat")
        self.assertEqual(classify_commit_message("Add in-app auto-updater and showcase guide"), "feat")
        self.assertEqual(classify_commit_message("chore: bump gradle wrapper"), "other")

    def test_infer_subsystem_from_paths_and_text(self) -> None:
        self.assertEqual(
            infer_subsystem_from_paths(["app/src/main/java/com/example/remote/RemoteConsoleActivity.kt"]),
            "Wireless Controller",
        )
        self.assertEqual(
            infer_subsystem_from_paths(["app/src/main/java/com/example/ai/GeminiModelRegistry.kt"]),
            "AI & Auth",
        )
        self.assertEqual(
            infer_subsystem_from_text("Tablet trackpad & Smart TV D-Pad disconnects over Bluetooth HID"),
            "Wireless Controller",
        )
        self.assertEqual(
            infer_form_factor_from_text("On my Tablet in landscape split view"),
            "Tablet (>=600dp)",
        )
        self.assertEqual(
            infer_form_factor_from_text("Controls fail on Smart TV host"),
            "Laptop / Smart TV",
        )

    def test_extract_referenced_issue_numbers(self) -> None:
        nums = extract_referenced_issue_numbers(
            [
                "fix(notch): prevent flicker (Fixes #12)",
                "feat(ai): model switcher closes #18 and resolves #12",
            ]
        )
        self.assertEqual(nums, [12, 18])

    def test_pick_best_option_id_case_insensitive_priority(self) -> None:
        field = {
            "id": "fld_status",
            "options": [
                {"id": "opt_1", "name": "Inbox"},
                {"id": "opt_2", "name": "Fixed in CI"},
                {"id": "opt_3", "name": "Done"},
            ],
        }
        self.assertEqual(pick_best_option_id(field, ["Fixed in CI", "Done"]), "opt_2")
        self.assertEqual(pick_best_option_id(field, ["Verified", "done"]), "opt_3")
        self.assertIsNone(pick_best_option_id(field, ["NonExistent"]))

    def test_sync_wiki_directory_generates_changelog_and_copies_pages(self) -> None:
        repo_root = SCRIPTS_DIR.parent
        with tempfile.TemporaryDirectory() as tmp:
            out_dir = Path(tmp)
            written = sync_wiki_directory(
                repo_root=repo_root,
                wiki_target_dir=out_dir,
                repo_slug="diksprmn60-netizen/KeyScribe",
                ci_status_note="Verified by Android CI #99",
            )
            names = {p.name for p in written}
            self.assertIn("Home.md", names)
            self.assertIn("KeyScribe-(Android).md", names)
            self.assertIn("_Sidebar.md", names)
            self.assertIn("Latest-Updates-and-Changelog.md", names)
            content = (out_dir / "Latest-Updates-and-Changelog.md").read_text(encoding="utf-8")
            self.assertIn("Verified by Android CI #99", content)
            self.assertIn("KeyScribe-debug-latest.apk", content)
            self.assertIn("projects/2", content)
            android_page = (out_dir / "KeyScribe-(Android).md").read_text(encoding="utf-8")
            self.assertIn("Live Auto-Synced Build Snapshot", android_page)
            self.assertIn("Verified by Android CI #99", android_page)
            self.assertTrue(len(SEED_ROADMAP_ITEMS) >= 8)
            self.assertTrue(any(item["slug"] == "ime-quick-macros" for item in SEED_ROADMAP_ITEMS))

        md = build_latest_updates_markdown(
            repo_slug="diksprmn60-netizen/KeyScribe",
            version_name="1.2.0",
            version_code="3",
            commits=[
                {
                    "sha": "abc1234",
                    "date": "2027-01-01",
                    "author": "dev",
                    "subject": "fix: handle hydrogen fallback",
                    "category": "fix",
                    "subsystem": "AI & Auth",
                }
            ],
            changelog_unreleased="### Added\n- Direct APK updater",
        )
        self.assertIn("abc1234", md)
        self.assertIn("AI & Auth", md)
        self.assertIn("Direct APK updater", md)

        tracking = build_tracking_issue_body(
            repo_slug="diksprmn60-netizen/KeyScribe",
            version_name="1.2.0",
            version_code="3",
            commits=[],
            ci_note="Run #10",
        )
        self.assertIn("keyscribe-bot-live-sync", tracking)
        self.assertIn("Run #10", tracking)


if __name__ == "__main__":
    unittest.main()
