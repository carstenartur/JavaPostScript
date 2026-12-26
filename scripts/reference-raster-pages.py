"""Generate missing Ghostscript references for trusted local --cases inputs on Linux."""
import argparse
import hashlib
from pathlib import Path
import subprocess
import tempfile

import zstandard


def generate(row, page, directory):
    name, x, y, width, height = row.split()
    source = Path(name)
    if hashlib.sha256(source.read_bytes()).hexdigest() != source.name:
        raise ValueError(f'Unexpected input digest for {source}')
    w, h = ((int(value)*25+2)//3 for value in (width, height))
    if not (0 < w <= 16384 and 0 < h <= 32768 and w*h <= 100_000_000):
        raise ValueError('Invalid raster extent')
    suffix = '' if page == 1 else f'-p{page}'
    dest = directory / f'600-{source.name}{suffix}.zst'
    if dest.exists():
        return
    with tempfile.TemporaryDirectory(dir=directory) as work:
        ppm = Path(work) / 'page.ppm'
        packed = Path(work) / 'page.zst'
        cmd = ['prlimit', '--as=1000000000', '--cpu=90', '--fsize=300001024', '--',
               'gs', '-q', '-dSAFER', '-dBATCH', '-dNOPAUSE', '-dFIXEDMEDIA',
               f'-dFirstPage={page}', f'-dLastPage={page}', '-dNumRenderingThreads=1',
               '-sDEVICE=ppmraw', '-dGraphicsAlphaBits=4', '-dTextAlphaBits=4',
               '-r600', f'-g{w}x{h}', '-sOutputFile='+str(ppm),
               '-c', f'{-int(x)} {-int(y)} translate', '-f', str(source.resolve())]
        if page == 1:
            cmd.extend(['-c', 'showpage'])
        subprocess.run(cmd, check=True, timeout=120)
        with ppm.open('rb') as raw, packed.open('xb') as sink:
            if raw.readline().strip() != b'P6':
                raise ValueError('Not RGB24')
            dimensions = raw.readline()
            while dimensions.startswith(b'#'):
                dimensions = raw.readline()
            if (list(map(int, dimensions.split())) != [w, h] or raw.readline().strip() != b'255'
                    or ppm.stat().st_size - raw.tell() != 3*w*h):
                raise ValueError('Unexpected PPM dimensions or payload')
            zstandard.ZstdCompressor(level=1).copy_stream(raw, sink)
        dest.hardlink_to(packed)


parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('cases', type=Path)
parser.add_argument('--output', type=Path, default=Path('gs98'))
args = parser.parse_args()
args.output.mkdir(parents=True, exist_ok=True)
manifest = Path('72.tsv').read_text().splitlines()
for line in args.cases.read_text().splitlines():
    if line.strip():
        index, number = map(int, line.split())
        if not (0 <= index < len(manifest) and number >= 1):
            parser.error('Invalid document or page')
        generate(manifest[index], number, args.output)
