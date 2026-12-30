from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import check

from check import changes, missing_links, private, report


class PreflightTest(unittest.TestCase):
    def test_private_names_without_opening_files(self):
        for name in ("local.properties", "upload.JKS", ".env.prod", "a.p8", "x.keystore", "Local.xcconfig"):
            self.assertTrue(private("app/" + name))
        self.assertFalse(private("docs/keystores.md"))

    def test_relative_paths_and_fragments(self):
        links = "[OK](../../AGENTS.md#start) [web](https://example.org) [bad](../gone.md)"
        self.assertEqual(["docs/gone.md"], list(missing_links("docs/process/a.md", links, {"AGENTS.md"})))

    def test_rename_binary_and_unusual_file_names(self):
        raw = "2\t1\t\0old\0new file\0-\t-\timage.png\0" + "0\t2\tfile\tname\n.kt\0"
        self.assertEqual([("new file", 3), ("image.png", None), ("file\tname\n.kt", 2)], list(changes(raw)))

    def test_review_budget_and_test_coverage_are_advisory(self):
        diff = [("apps/desktop/src/main/a.kt", 400), ("shared/database/schemas/a.json", 800)]
        notes = "\n".join(report(diff))
        self.assertIn("no test files", notes)
        self.assertNotIn("slices", notes)
        notes = "\n".join(report(diff + [("shared/app/src/commonTest/t.kt", 1)]))
        self.assertIn("slices", notes)
        self.assertNotIn("no test files", notes)

    def test_archive_and_window_trigger_specific_review(self):
        diff = [("apps/desktop/src/main/desktop/shell/Tray.kt", 1), ("app/archive/Store.kt", 1)]
        notes = "\n".join(report(diff))
        self.assertIn("visual-review.md", notes)
        self.assertIn("ADR 0011", notes)


    def test_partial_staging_uses_only_indexed_version_of_guide(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(check, "ROOT", Path(tmp)):
            check.git("init", "--quiet")
            for name in check.GUIDES:
                guide = Path(tmp, name)
                guide.parent.mkdir(parents=True, exist_ok=True)
                guide.write_text("ok", encoding="utf-8")
            check.git("add", ".")
            guide.write_text("[Missing](gone.md)", encoding="utf-8")
            self.assertEqual([], list(check.index_errors()))
            check.git("add", ".")
            guide.write_text("ok", encoding="utf-8")
            self.assertIn("gone.md", next(check.index_errors()))
