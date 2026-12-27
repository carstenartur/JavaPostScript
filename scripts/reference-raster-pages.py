"""Generate missing Ghostscript references for trusted local --cases inputs on Linux."""
import argparse
from contextlib import nullcontext
import hashlib
import sys
from pathlib import Path
import subprocess
import tempfile

import zstandard


def geometry(row):
    name, x, y, width, height = row.split()
    source = Path(name)
    if hashlib.sha256(source.read_bytes()).hexdigest() != source.name:
        raise ValueError(f'Unexpected input digest for {source}')
    w, h = ((int(value)*25+2)//3 for value in (width, height))
    if not (0 < w <= 16384 and 0 < h <= 32768 and w*h <= 100_000_000):
        raise ValueError('Invalid raster extent')
    return source, int(x), int(y), w, h


def complete(row, directory):
    # One uninterrupted Ghostscript job. No page ranges or artificial showpage.
    source, x, y, w, h = geometry(row)
    cmd = ['prlimit', '--as=1000000000', '--cpu=3600', '--',
           'gs', '-q', '-dSAFER', '-dBATCH', '-dNOPAUSE', '-dFIXEDMEDIA',
           '-dNumRenderingThreads=1', '-sDEVICE=ppmraw', '-dGraphicsAlphaBits=4',
           '-dTextAlphaBits=4', '-r600', f'-g{w}x{h}', '-sOutputFile=-',
           '-sstdout=%stderr', '-c', f'{-x} {-y} translate', '-f', str(source.resolve())]
    count = 0
    with tempfile.TemporaryDirectory(dir=directory) as work, subprocess.Popen(
            cmd, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE) as process:
        raw = process.stdout
        try:
            while header := raw.readline(256):
                if header.strip() != b'P6':
                    raise ValueError('Not RGB24')
                dimensions = raw.readline(256)
                while dimensions.startswith(b'#'):
                    dimensions = raw.readline(256)
                if list(map(int, dimensions.split())) != [w, h] or raw.readline(32).strip() != b'255':
                    raise ValueError('Invalid PPM header')
                count += 1
                suffix = '' if count == 1 else f'-p{count}'
                packed = Path(work) / f'600-{source.name}{suffix}.zst'
                if directory is None:
                    sys.stdout.buffer.write(f'P6\n{w} {h}\n255\n'.encode('ascii'))
                    output = nullcontext(sys.stdout.buffer)
                else:
                    output = zstandard.ZstdCompressor(level=1).stream_writer(packed.open('xb'))
                with output as out:
                    remaining = 3*w*h
                    while remaining:
                        chunk = raw.read(min(262144, remaining))
                        if not chunk:
                            raise ValueError('Incomplete PPM')
                        out.write(chunk)
                        remaining -= len(chunk)
            if process.wait() or not count:
                raise ValueError(f'Ghostscript failed or produced no pages for {source}')
        finally:
            if process.poll() is None:
                process.kill()
        for packed in Path(work).iterdir():
            (directory / packed.name).hardlink_to(packed)
    return count


def generate(row, page, directory):
    source, x, y, w, h = geometry(row)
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
parser.add_argument('cases', type=Path, help='input page list, or new output list with --whole')
parser.add_argument('--whole', nargs='+', type=int, help='render all pages for these document indices')
parser.add_argument('--ppm-stdout', action='store_true',
                    help='stream complete P6 jobs for an existing cases file and verify page counts')
parser.add_argument('--output', type=Path, default=Path('gs98'))
args = parser.parse_args()
manifest = Path('72.tsv').read_text().splitlines()
if args.ppm_stdout:
    if args.whole:
        parser.error('Streaming requires an existing cases file')
    counts = {}
    previous = None
    for line in args.cases.read_text().splitlines():
        index, number = map(int, line.split())
        if (not 0 <= index < len(manifest) or number != counts.get(index, 0)+1
                or (number > 1 and previous != index)):
            parser.error('Expected complete consecutive jobs')
        counts[index] = number
        previous = index
    if not counts:
        parser.error('Empty cases file')
    for index, expected in counts.items():
        actual = complete(manifest[index], None)
        if actual != expected:
            raise ValueError(f'Job {index} produced {actual} pages, expected {expected}')
    raise SystemExit
args.output.mkdir(parents=True, exist_ok=True)
if args.whole:
    if args.cases.exists() or len(set(args.whole)) != len(args.whole) or any(
            i < 0 or i >= len(manifest) for i in args.whole):
        parser.error('Expected new cases file and distinct valid indices')
    cases = []
    for index in args.whole:
        count = complete(manifest[index], args.output)
        cases.extend(f'{index}\t{number}\n' for number in range(1, count+1))
    with args.cases.open('x') as output:
        output.writelines(cases)
    raise SystemExit
for line in args.cases.read_text().splitlines():
    if line.strip():
        index, number = map(int, line.split())
        if not (0 <= index < len(manifest) and number >= 1):
            parser.error('Invalid document or page')
        generate(manifest[index], number, args.output)
