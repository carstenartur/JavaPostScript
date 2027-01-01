# SPDX-License-Identifier: MIT
"""Offline mutation checks for the independent Level 1 and 2 crosswalk."""
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
import unittest

if __package__:
    from . import audit_level12 as audit
else:
    import audit_level12 as audit


class LevelReviewTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.index = audit.baseline(audit.ROOT / audit.INDEX)
        cls.registry = list(audit.table(audit.ROOT / "docs/language-levels.tsv",
                                        "name level scope binding".split()))
        cls.repeats = audit.audit_bindings(cls.index, cls.registry)
        cls.cases = list(audit.table(audit.ROOT / audit.CASES, "id levels section examples focus".split()))
        project = runpy.run_path(str(audit.ROOT / "scripts/audit-plrm.py"))
        cls.matrix = project["matrix"](project["audit"]())
        cls.programs = project["shared_tests"]()

    def check_cases(self, rows):
        audit.audit_cases(rows, self.repeats, self.matrix, self.programs)

    def test_pdf_identity_and_page_drift(self):
        with TemporaryDirectory() as work:
            page = Path(work) / "copy.tsv"
            data = (audit.ROOT / audit.INDEX).read_text(encoding="utf-8")
            page.write_bytes(data.replace("\n", "\r\n").encode("utf-8"))
            self.assertEqual(self.index, audit.baseline(page))
            page.write_text(data.replace("\t527\t", "\t528\t", 1), encoding="utf-8")
            with self.assertRaisesRegex(SystemExit, "page index"):
                audit.baseline(page)
            # An unrelated input must be rejected before invoking Poppler.
            with self.assertRaisesRegex(SystemExit, "reviewed Adobe"):
                audit.extract(page)

    def test_swapping_levels_preserves_counts_but_fails_review(self):
        changed = [(n, {"pop": "2", "filter": "1"}.get(n, tier), scope, binding)
                   for n, tier, scope, binding in self.registry]
        with self.assertRaisesRegex(SystemExit, "filter.*pop"):
            audit.audit_bindings(self.index, changed)

    def test_dictionary_binding_cannot_be_substituted(self):
        changed = [(n, tier, scope, "registry" if n == "UserObjects" else binding)
                   for n, tier, scope, binding in self.registry]
        with self.assertRaisesRegex(SystemExit, "UserObjects"):
            audit.audit_bindings(self.index, changed)

    def test_behavior_deletion_or_duplication(self):
        self.check_cases(self.cases)
        with self.assertRaisesRegex(SystemExit, "Missing level reviews"):
            self.check_cases([row for row in self.cases if row[0] != "language.copy"])
        with self.assertRaisesRegex(SystemExit, "duplicate"):
            self.check_cases(self.cases + [self.cases[0]])

    def test_existing_but_unrelated_example(self):
        changed = [(key, levels, section, "audit.scan.min" if key == "feature.binary" else tests, focus)
                   for key, levels, section, tests, focus in self.cases]
        with self.assertRaisesRegex(SystemExit, "lost its link"):
            self.check_cases(changed)

    def test_evidence_keeps_unavailable_and_open_rows_distinct(self):
        # Artificial states keep this independent of future human sign-off.
        rows = {
            ("feature.hardware", "2"): ("", "6.2", "", "unavailable", "", "", "deviceinfo.hardware"),
            ("feature.inventory-review", "1"): ("", "A", "", "open", "", "", "-"),
            ("feature.inventory-review", "2"): ("", "A", "", "open", "", "", "-"),
        }
        data = {(name, tier): (section, state, tests)
                for name, tier, section, state, _, _, _, _, tests in audit.evidence(self.index, rows, self.programs)}
        self.assertEqual(("6.2", "unavailable", "deviceinfo.hardware"), data["feature.hardware", "2"])
        self.assertEqual(("A", "open", "-"), data["feature.inventory-review", "1"])
        self.assertEqual(("A", "open", "-"), data["feature.inventory-review", "2"])

    def test_evidence_has_each_level_row_once_with_categorized_tests(self):
        rows = list(audit.evidence(self.index, self.matrix, self.programs))
        self.assertEqual(657, len(rows))
        self.assertEqual({key for key in self.matrix if key[1] in {"1", "2"}},
                         {(name, tier) for name, tier, *_ in rows})
        for name, tier, section, _, _, positive, negative, graphics, tests in rows:
            self.assertEqual(positive + negative + graphics, 0 if tests == "-" else len(tests.split(",")),
                             (name, tier, section))


if __name__ == "__main__":
    unittest.main()
