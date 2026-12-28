"""Synthetic oracle and accounting checks. No external converters required."""
import struct
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

from PIL import Image

from compare import ENGINES, ORDER, report
from quality import assess, reference


class QualityTest(unittest.TestCase):
    def test_white_logo_on_transparent_paper(self):
        logo = Image.new('RGBA', (30, 20))
        logo.paste('white', (0, 0, 5, 5))
        self.assertTrue(assess(logo, logo.copy())['valid'])
        shifted = Image.new('RGBA', logo.size)
        shifted.paste('white', (10, 0, 15, 5))
        self.assertFalse(assess(logo, shifted)['valid'])
        self.assertFalse(assess(logo, Image.new('RGBA', logo.size))['valid'])
        self.assertFalse(assess(logo, logo.resize((32, 20)))['valid'])

    def test_missing_ink_on_opaque_white_plot(self):
        white = Image.new('RGBA', (100, 100), 'white')
        plot = white.copy()
        plot.paste('black', (0, 1, 100, 2))
        self.assertFalse(assess(plot, white)['valid'])
        self.assertTrue(assess(plot, plot.copy())['valid'])

    def test_dos_reference_uses_program_and_fractional_bounds(self):
        with TemporaryDirectory() as tmp, patch('quality.raster') as raster:
            work = Path(tmp)
            eps = work / 'header.eps'
            ps = (b'%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 10 10 151 81\n'
                  b'%%HiResBoundingBox: 10.5 10.5 150.5 80.5\n%%EndComments\nshowpage\n')
            header = struct.pack('<4sII', b'\xc5\xd0\xd3\xc6', 30, len(ps)) + bytes(18)
            eps.write_bytes(header + ps + b'preview')
            reference(eps, work)
            path, args = raster.call_args.args
            self.assertEqual(ps, path.read_bytes())
            self.assertIn('-g280x140', args)
            self.assertIn('-10.500000000 -10.500000000 translate', args)

    def test_paired_results_exclude_fast_invalid_outputs(self):
        self.assertEqual(sorted(ORDER), list('AAAABBBBCCCC'))
        self.assertEqual(ORDER[:6], ORDER[:6][::-1])
        self.assertEqual(ORDER[6:], ORDER[6:][::-1])
        def item(cpu, valid):
            return {'cpuUs': cpu, 'valid': valid, 'checks': {
                'pdf': {'alphaError': 0.0, 'inkError': 0.0 if valid else 1.0}}}
        a, b = ENGINES
        summary = report([
            {'file': 'charts/good.eps', 'results': {a: item(100, True), b: item(200, True)}},
            {'file': 'charts/bad.eps', 'results': {a: item(100, True), b: item(1, False)}},
            {'file': 'charts/fault.eps', 'results': {a: {'error': 'fault'}, b: item(10, True)}}])
        self.assertIn('| All | 3 | 2 | 2 | 1 | 2.0000 |', summary)
