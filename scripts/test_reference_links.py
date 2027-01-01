"""Mutation tests for the source evidence check. No network or third-party modules."""
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import reference_links as audit
import reference_report


class ReportTest(unittest.TestCase):
    def test_revision_and_links(self):
        revision = "a" * 40
        page = "".join(reference_report.report(revision))
        self.assertIn(f"/blob/{revision}/", page)
        self.assertIn("programs.tsv#L", page)
        self.assertIn("graphics.tsv#L", page)
        self.assertIn(".java#L", page)
        self.assertIn("PLRM.pdf#page=", page)
        self.assertIn("language.&lt;&lt;", page)
        self.assertIn("Adobe Systems Incorporated", page)

    def test_rejects_non_commit(self):
        with self.assertRaises(ValueError):
            next(reference_report.report("main"))


class SourceLinksTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.folder = self.root / audit.JAVA
        self.folder.mkdir(parents=True)
        self.doc = self.root / "conformance/tokens.md"
        self.doc.parent.mkdir()
        self.doc.write_text("PLRM §3.14", encoding="utf-8")
        self.src = self.folder / "Input.java"
        self.src.write_text("package p;\n/** PLRM §3.14 */\nclass Input {}", encoding="utf-8")
        self.entries = [("tokens.md", "Input")]

    def check(self):
        with patch.object(audit, "LOCAL", set()):
            return audit.sources(self.root, self.entries)

    def test_summary_separates_device_absences_and_open_requirements(self):
        rows = {("test", level): (None, None, None, state)
                for level, state in zip("123", ("verified", "unavailable", "open"))}
        readme = "| 1 | 1 | 0 | 0 |\n| 2 | 0 | 1 | 0 |\n| 3 | 0 | 0 | 1 |"
        audit.check_summary(readme, rows)
        with self.assertRaisesRegex(SystemExit, "review totals"):
            audit.check_summary(readme.replace("| 3 | 0 | 0 | 1 |", "| 3 | 1 | 0 | 0 |"), rows)

    def test_links_to_the_comment(self):
        self.assertTrue(self.check()[1]["Input"].endswith("Input.java#L2"))

    def test_literals_are_not_references(self):
        self.src.write_text('class Input { String s="// PLRM §3.14"; String b="""\n'
                            '/* RFC 1951 */\n"""; }', encoding="utf-8")
        with self.assertRaisesRegex(SystemExit, "Missing specification comment"):
            self.check()

    def test_missing_document(self):
        self.doc.unlink()
        with self.assertRaisesRegex(SystemExit, "Missing language reference"):
            self.check()

    def test_untracked_class(self):
        (self.folder / "New.java").touch()
        with self.assertRaisesRegex(SystemExit, "Review source coverage"):
            self.check()

    def test_missing_class(self):
        self.src.unlink()
        with self.assertRaisesRegex(SystemExit, "Unknown or host-only"):
            self.check()

    def test_duplicate_report(self):
        self.entries *= 2
        with self.assertRaisesRegex(SystemExit, "Duplicate"):
            self.check()

    def test_outside_report(self):
        self.entries = [("../tokens.md", "Input")]
        with self.assertRaisesRegex(SystemExit, "invalid report"):
            self.check()


if __name__ == "__main__":
    unittest.main()
