"""CLI regression tests using only the Python standard library."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).with_name('compare-raster-runs.py')


def result(index, ms):
    return {'index': index, 'file': f'files/{index}', 'page': 1, 'sha': f'{index:064x}',
            'ms': ms, 'openMs': ms / 4, 'bandMs': 3 * ms / 4,
            'pass': True, 'mae': .02, 'inkError': .2, 'mass': 1}


class RasterRunsTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.old = Path(temp.name) / 'old'
        self.new = Path(temp.name) / 'new'
        self.rows = [result(0, 10), result(1, 10), result(2, 80)]
        self.write(self.old, self.rows)

    @staticmethod
    def write(path, rows):
        path.write_text(''.join(json.dumps(row) + '\n' for row in rows), encoding='utf-8')

    def check(self, rows, status, *options):
        self.write(self.new, rows)
        proc = subprocess.run([sys.executable, str(SCRIPT), str(self.old), str(self.new),
                               '--expected-count', '3', *options], capture_output=True, text=True)
        self.assertEqual(status, proc.returncode, proc.stderr)
        return proc.stdout + proc.stderr

    def test_hashes_independent_of_row_order(self):
        message = self.check(reversed(self.rows), 0, '--max-slowdown', '0')
        self.assertIn('3/3 identical', message)
        self.assertIn('median 10.000 -> 10.000', message)
        message = self.check([result(0, 10), result(1, 10), dict(result(2, 1), sha='a'*64)], 1)
        self.assertIn('(2, 1)', message)

    def test_limit_applies_to_total_and_includes_boundary(self):
        rows = [result(0, 5), result(1, 5), result(2, 100)]
        self.assertIn('+10.00%', self.check(rows, 0, '--max-slowdown', '10'))
        self.check(rows, 1, '--max-slowdown', '9')
        self.check(rows, 0)
        for limit in ('-1', 'NaN', 'inf'):
            self.check(rows, 2, '--max-slowdown', limit)

    def test_missing_duplicate_or_mismatched_page(self):
        self.check(self.rows[:2], 2)
        self.check([self.rows[0], *self.rows[:2]], 2)
        for field, value in [('index', 3), ('file', 'other'), ('page', 2), ('index', False), ('page', 0)]:
            self.check([{**self.rows[0], field: value}, *self.rows[1:]], 2)

    def test_invalid_fingerprint_reference_or_time(self):
        for field, value in [('sha', None), ('sha', 'z'*64), ('sha', 'a'*63), ('pass', False),
                             ('pass', 1), ('error', 'failed'), ('mass', 0), ('mae', .021),
                             ('inkError', .201), ('ms', float('nan')), ('ms', float('inf')),
                             ('ms', True), ('bandMs', -1), ('openMs', 9)]:
            with self.subTest(field=field, value=value):
                self.check([{**self.rows[0], field: value}, *self.rows[1:]], 2)
        self.check([result(i, 0) for i in range(3)], 2)

    def test_invalid_baseline(self):
        self.old.write_text('broken JSON\n', encoding='utf-8')
        self.check(self.rows, 2)


if __name__ == '__main__':
    unittest.main()
