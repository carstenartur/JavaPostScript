"""Independent raster check of one-page outputs, outside the timed interval."""
import math
import re
import struct
import subprocess
from pathlib import Path
from tempfile import TemporaryDirectory

from PIL import Image, ImageChops, ImageStat

DPI = 144
ALPHA_TOLERANCE = 0.18
INK_TOLERANCE = 0.35


def raster(source, prefix=()):
    with TemporaryDirectory() as work:
        target = Path(work) / 'page-%02d.png'
        command = ['gs', '-q', '-dSAFER', '-dNOPAUSE', '-dBATCH', '-dPDFSTOPONERROR',
                   '-sDEVICE=pngalpha', '-dGraphicsAlphaBits=4', '-dTextAlphaBits=4',
                   f'-r{DPI}', f'-sOutputFile={target}', *prefix, '-f', str(source)]
        result = subprocess.run(command, capture_output=True, timeout=6)
        files = list(Path(work).glob('page-*.png'))
        if result.returncode:
            raise ValueError(f'Ghostscript failed ({result.returncode}): '
                             + (result.stdout + result.stderr).decode(errors='replace')[:140])
        if len(files) != 1:
            raise ValueError(f'Expected one page, found {len(files)}')
        with Image.open(files[0]) as image:
            if image.width * image.height > 16_000_000:
                raise ValueError('Unexpected page size')
            return image.convert('RGBA')


def reference(fixture, work):
    """Use only the PostScript section for the oracle. Converters get original bytes."""
    source = fixture.read_bytes()
    if source.startswith(b'\xc5\xd0\xd3\xc6'):
        if len(source) < 28:
            raise ValueError('Truncated DOS EPS reference')
        start, length = struct.unpack_from('<II', source, 4)
        if start < 28 or not length or start + length > len(source):
            raise ValueError('Malformed DOS EPS reference')
        source = source[start:start+length]
    # The pinned corpus has explicit header bounds and one showpage per file.
    header = source[:8192].split(b'%%EndComments', 1)[0]
    for key in (b'HiResBoundingBox', b'BoundingBox'):
        match = re.search(rb'^%%' + key + rb':([^\r\n]+)', header, re.M)
        if match:
            x, y, right, top = map(float, match[1].split())
            break
    else:
        raise ValueError('Missing reference bounding box')
    width, height = (math.floor(n * DPI / 72 + 0.5) for n in (right - x, top - y))
    if min(width, height) <= 0 or width * height > 16_000_000:
        raise ValueError('Unexpected EPS dimensions')
    file = work / 'reference.ps'
    file.write_bytes(source)
    return raster(file, ['-dNOEPS', '-dFIXEDMEDIA', f'-g{width}x{height}', '-c',
                         f'{-x:.9f} {-y:.9f} translate'])


def mass(channel):
    return ImageStat.Stat(channel).sum[0]


def layers(image, size):
    # Align the lower-left corners on a transparent page. No scaling or registration.
    aligned = Image.new('RGBA', size)
    aligned.paste(image, (0, size[1] - image.height))
    red, green, blue, alpha = aligned.convert('RGBa').split()
    ink = [ImageChops.subtract(alpha, c) for c in (red, green, blue)]
    return alpha, ink


def strongest(channels):
    red, green, blue = channels
    return ImageChops.lighter(red, ImageChops.lighter(green, blue))


def assess(expected, produced):
    if any(abs(a-b) > 1 for a, b in zip(expected.size, produced.size)):
        return {'valid': False, 'error': f'Page {produced.size} vs reference {expected.size}'}
    size = tuple(max(a,b) for a,b in zip(expected.size, produced.size))
    a, left = layers(expected, size)
    b, right = layers(produced, size)
    # Alpha catches white artwork on transparent paper. White-background RGB
    # additionally catches missing curves on an opaque white plot background.
    coverage = mass(ImageChops.lighter(a, b))
    if not mass(a) or not mass(b):
        return {'valid': False, 'error': 'Blank page or blank reference'}
    alpha = mass(ImageChops.difference(a, b)) / coverage
    ink = mass(ImageChops.lighter(strongest(left), strongest(right)))
    delta = strongest([ImageChops.difference(x, y) for x, y in zip(left, right)])
    color = mass(delta) / max(ink, 1)
    return {'size': produced.size, 'alphaError': alpha, 'inkError': color,
            'valid': alpha <= ALPHA_TOLERANCE and color <= INK_TOLERANCE}
