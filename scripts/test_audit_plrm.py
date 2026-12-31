"""Mutation tests for the PLRM audit. Only temporary copies are modified."""
from pathlib import Path
import runpy
import shutil
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[1]


class ReviewTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.base = Path(folder.name)
        for directory in ("docs", "conformance", "src/browser/test", "scripts"):
            (self.base / directory).mkdir(parents=True)
        for file in ("scripts/audit-plrm.py", "docs/plrm-8.1.txt", "docs/conformance.tsv",
                     "docs/language-levels.tsv", "conformance/features.tsv",
                     "src/browser/test/programs.tsv", "src/browser/test/graphics.tsv"):
            shutil.copyfile(ROOT / file, self.base / file)
        self.reviews = self.base / "conformance/reviews.tsv"
        self.report = self.base / "conformance/check.md"
        self.report.write_text("# Review\n", encoding="utf-8")
        self.script = runpy.run_path(str(self.base / "scripts/audit-plrm.py"))
        # Isolate one operator so more reviewed groups can be added independently.
        statuses = self.base / "docs/conformance.tsv"
        with statuses.open("w", encoding="utf-8") as out:
            for row in (ROOT / "docs/conformance.tsv").read_text(encoding="utf-8").splitlines():
                if row.startswith("pop\t"):
                    row = "pop\tverified"
                else:
                    row = row.replace("\tverified", "\timplemented-unverified")
                print(row, file=out)
        self.header = "id\tlevel\tdecision\treport\ttests\n"
        self.rows = [f"language.pop\t{level}\tverified\tcheck.md\toperand.pop.top,operand.pop.empty\n"
                     for level in "123"]

    def audit(self, lines):
        self.reviews.write_text(self.header + "".join(lines), encoding="utf-8")
        return self.script["matrix"](self.script["audit"]())

    def test_partial_review_keeps_release_blocked(self):
        result = self.audit(self.rows)
        self.assertEqual("verified", result["language.pop", "1"][3])
        with self.assertRaisesRegex(SystemExit, "review incomplete"):
            self.script["require_ready"](result)

    def test_missing_level_or_repeated_row(self):
        with self.assertRaisesRegex(SystemExit, "Missing level review"):
            self.audit(self.rows[1:])
        with self.assertRaisesRegex(SystemExit, "repeated review"):
            self.audit(self.rows + self.rows[:1])

    def test_missing_or_inapplicable_case(self):
        for case in ("unknown.fixture", "profile.second"):
            with self.subTest(case=case), self.assertRaisesRegex(SystemExit, "inapplicable test"):
                self.audit([self.rows[0].replace("operand.pop.top", case)] + self.rows[1:])

    def test_negative_only_and_duplicate_evidence(self):
        with self.assertRaisesRegex(SystemExit, "positive evidence"):
            self.audit([row.replace("operand.pop.top,", "") for row in self.rows])
        with self.assertRaisesRegex(SystemExit, "Repeated evidence"):
            self.audit([row.replace("operand.pop.empty", "operand.pop.top") for row in self.rows])

    def test_no_empty_verification_for_features_dictionaries_or_procedures(self):
        for name, level in (("feature.execution", "1"), ("language.errordict", "2"),
                            ("ProcSet.FontSetInit.StartData", "3")):
            with self.subTest(name=name), self.assertRaisesRegex(SystemExit, "positive evidence"):
                self.audit(self.rows + [f"{name}\t{level}\tverified\tcheck.md\t-\n"])

    def test_invalid_report(self):
        for name in ("../docs/CONFORMANCE.md", "unknown.md"):
            with self.assertRaisesRegex(SystemExit, "Missing review report"):
                self.audit([row.replace("check.md", name) for row in self.rows])
        self.report.write_text("   ", encoding="utf-8")
        with self.assertRaisesRegex(SystemExit, "Missing review report"):
            self.audit(self.rows)

    def test_mandatory_behavior_cannot_be_waived(self):
        with self.assertRaisesRegex(SystemExit, "Invalid decision"):
            self.audit([row.replace("verified", "unavailable") for row in self.rows])


if __name__ == "__main__":
    unittest.main()
