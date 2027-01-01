# SPDX-License-Identifier: MIT
"""No external documents or interpreter needed."""
import hashlib
from pathlib import Path
import tempfile
import unittest

from compare import compare, manifest
from report import summarize


class Inputs(unittest.TestCase):
    def test_hash_and_identity(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            data = b'%!PS\nshowpage\n'
            sha = hashlib.sha256(data).hexdigest()
            (root/'inputs').mkdir()
            (root/'inputs'/sha).write_bytes(data)
            line = f'inputs/{sha} -1 5 1 3\n'
            index = root/'72.tsv'
            index.write_text(line)
            self.assertEqual([(0, sha, -1, 5, 1, 3, 9, 25)], manifest(root))
            index.write_text(line * 2)
            with self.assertRaises(ValueError):
                manifest(root)
            index.write_text(line)
            (root/'inputs'/sha).write_bytes(b'changed')
            with self.assertRaises(ValueError):
                manifest(root)


class Ppm(unittest.TestCase):
    def pair(self, rgb, candidate):
        with tempfile.TemporaryDirectory() as tmp:
            a, b = Path(tmp, 'a'), Path(tmp, 'b')
            a.write_bytes(b'P6\n# test\n1 1\n255\n' + rgb)
            b.write_bytes(b'P6\n1 1\n255\n' + candidate)
            return compare(a, b, 1, 1)

    def test_white_and_absolute_errors(self):
        self.assertEqual(self.pair(b'\xff'*3, b'\xff'*3)[-1], 'MISS')
        self.assertEqual(self.pair(b'\x00'*3, b'\x05'*3)[:3], (15, 765, 750))
        self.assertEqual(self.pair(b'\x00'*3, b'\x05'*3)[-1], 'OK')
        self.assertEqual(self.pair(b'\x00'*3, b'\x06'*3)[-1], 'MISS')

    def test_relative_error_and_truncation(self):
        self.assertEqual(self.pair(bytes([250]*3), bytes([251]*3))[-1], 'OK')
        self.assertEqual(self.pair(bytes([250]*3), bytes([252]*3))[-1], 'MISS')
        for bad in (b'a', b'abcd'):
            with self.assertRaises(ValueError):
                self.pair(b'abc', bad)


class Report(unittest.TestCase):
    def test_report_rechecks_data(self):
        row = dict(index='0', input_sha256='0'*64, x_pt='0', y_pt='0', width_pt='1',
                   height_pt='1', width_px='9', height_px='9', absolute_rgb_error='0',
                   reference_ink='100', actual_ink='100', normalized_mae='0', ink_error='0',
                   status='OK', first='jvm', gs_cpu_ns='200', gs_wall_ns='220',
                   jvm_cpu_ns='400', jvm_wall_ns='440')
        report = summarize([row])
        self.assertEqual(1, report['exact'])
        self.assertEqual(2, report['jvm_over_gs_cpu']['median_pair'])
        for bad in ([row, row], [dict(row, actual_ink='101')], [dict(row, status='MISS')],
                    [dict(row, gs_cpu_ns='0')], [dict(row, width_px='8')]):
            with self.assertRaises(ValueError):
                summarize(bad)


if __name__ == '__main__':
    unittest.main()
