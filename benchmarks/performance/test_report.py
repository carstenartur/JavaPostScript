import contextlib
import io
import json
from pathlib import Path
import tempfile
import unittest

import report


class Decisions(unittest.TestCase):
    def test_thresholds(self):
        for head, count in [([105]*4, 0), ([110, 110, 99, 99], 2), ([106, 106, 106, 80], 3)]:
            self.assertEqual(count, report.compare([100]*4, head, .05)[1])
        self.assertEqual(("new", 4), report.compare([0]*4, [64]*4, .10, 64))
        self.assertEqual(0, report.compare([1]*4, [32]*4, .10, 64)[1])

    def test_validation_and_annotations(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            for i in range(1, 5):
                for side in ("base", "head"):
                    rows = []
                    for name, key, value in report.CASES:
                        slower = side == "head" and i != 2 and name.endswith(".renderSvg")
                        rows.append(dict(benchmark=name, params={key: value}, mode="avgt", threads=1,
                                         forks=1, warmupIterations=4, measurementIterations=5,
                                         primaryMetric=dict(scoreUnit="us/op", score=110 if slower else 100),
                                         secondaryMetrics={"gc.alloc.rate.norm": dict(scoreUnit="B/op", score=70)}))
                    path = out / f"{side}-{i}.json"
                    path.write_text(json.dumps(rows))
            stream = io.StringIO()
            with contextlib.redirect_stdout(stream):
                report.report(out, "abc", "def")
            self.assertEqual(1, stream.getvalue().count("::warning"))
            self.assertIn("renderSvg time +10.0% (3/4", stream.getvalue())
            for invalid in [rows[:-1], rows + rows[:1]]:
                path.write_text(json.dumps(invalid))
                with self.assertRaises(ValueError):
                    report.read(path)
            for unit, score in (("ms/op", 100), ("us/op", float("nan")), ("us/op", 0)):
                rows[0]["primaryMetric"].update(scoreUnit=unit, score=score)
                path.write_text(json.dumps(rows))
                with self.assertRaises(ValueError):
                    report.read(path)


if __name__ == "__main__":
    unittest.main()
