"""Framing tests use opaque synthetic bytes. They do not establish Type 14 support."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).with_name('chameleon-probe.py')


class ProbeTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        self.master, self.descriptors, self.output = root/'master', root/'descriptors', root/'test.ps'
        self.master.write_bytes(b'\n \x00\xff\r\n%%EndData\n')
        self.descriptors.write_bytes(b' \x04\x00\x80\r')

    def make(self, *options, face='Probe-Regular', status=0):
        proc = subprocess.run([sys.executable, SCRIPT, self.master, self.descriptors, face,
                               self.output, *options], capture_output=True)
        self.assertEqual(proc.returncode, status, proc.stderr)
        self.assertEqual(proc.stdout, b'')

    def test_exact_framing_and_guards(self):
        self.make('--master-key', 'M', '--descriptor-key', 'D', '--code', '254')
        data = self.output.read_bytes()
        tail = data
        for path, key, reference in ((self.master, b'/M', b''), (self.descriptors, b'/D', b' /M')):
            raw = path.read_bytes()
            self.assertIn(hashlib.sha256(raw).hexdigest().encode(), data)
            start = re.search(rb'%%BeginData: (\d+) Binary Bytes\n', tail)
            self.assertIsNotNone(start)
            size = int(start[1])
            block = tail[start.end():start.end()+size]
            self.assertEqual(block, key+b' '+str(len(raw)).encode()+reference+b' StartData\n'+raw)
            tail = tail[start.end()+size:]
            self.assertTrue(tail.startswith(b'\n%%EndData\n'))
        self.assertEqual(data.count(b'/Probe-Regular /Font absent'), 2)
        self.assertIn(b'/Probe-Regular /Font findresource', tail)
        self.assertIn(b'f /FontType get 14 ne', tail)
        self.assertIn(b'f /Encoding get 254 get', tail)
        self.assertIn(b'/sample <FE> def', tail)
        self.assertNotIn(b'findfont', data)
        if os.name == 'posix':
            self.assertEqual(self.output.stat().st_mode & 0o077, 0)

    def test_no_overwrite(self):
        self.output.write_bytes(b'keep')
        self.make(status=2)
        self.assertEqual(self.output.read_bytes(), b'keep')

    def test_bad_arguments_leave_no_job(self):
        self.make(face='Face\nshowpage', status=2)
        self.make('--master-key', 'invalid/key', status=2)
        self.make('--master-key', 'same', '--descriptor-key', 'same', status=2)
        self.make('--code', '256', status=2)
        self.descriptors.write_bytes(b'')
        self.make(status=2)
        self.assertFalse(self.output.exists())


if __name__ == '__main__':
    unittest.main()
