# SPDX-License-Identifier: MIT
"""Cold, paired renders of pinned PS/EPS inputs. Linux, Python 3.11+, NumPy."""
import argparse
import concurrent.futures
import csv
import ctypes
import hashlib
import os
from pathlib import Path
import random
import resource
import subprocess
import tempfile
import time

import numpy as np

# Canonical metadata, not copies of documents, ICC profiles or font files.
PINNED = {
    '72.tsv': '04c8e851ceeb1c72aecebd1499e8eda4e04c2957020de78cf22281a37d948a41',
    'faces.bin': '70f2a1714dd0f4fc57b7cc1664900adfcdc728ff186967931c9df709f7735d4f',
    'grid.bin': '9ca11fd57dde77add8c0b4f9033c6f6206a1f26df4f6951596f03295b0bdced7',
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def digest(path):
    with path.open('rb') as src:
        return hashlib.file_digest(src, 'sha256').hexdigest()


def manifest(corpus):
    rows = []
    hashes = set()
    for i, line in enumerate((corpus/'72.tsv').read_text(encoding='ascii').splitlines()):
        name, left, bottom, width, height = line.split()
        src = corpus/name
        sha = src.name
        require(name == 'inputs/' + sha and not src.is_symlink() and src.is_file(), f'Input {i}')
        require(sha not in hashes and sha == digest(src), f'Hash or duplicate at row {i}')
        hashes.add(sha)
        x, y, w, h = map(int, (left, bottom, width, height))
        require(0 < w <= 20000 and 0 < h <= 20000 and abs(x)+abs(y) <= 100000, f'Box {i}')
        cols, lines = (w*25+2)//3, (h*25+2)//3
        require(cols*lines <= 100_000_000, f'Pixel budget {i}')
        rows.append((i, sha, x, y, w, h, cols, lines))
    require(rows, 'Empty corpus')
    return rows


def block_network(file):
    lib = ctypes.CDLL('libseccomp.so.2')
    lib.seccomp_init.restype = ctypes.c_void_p
    ctx = ctypes.c_void_p(lib.seccomp_init(0x7fff0000))  # SCMP_ACT_ALLOW
    require(ctx.value, 'seccomp_init')
    try:
        for name in (b'socket', b'socketpair', b'connect'):
            number = lib.seccomp_syscall_resolve_name(name)
            require(number >= 0 and lib.seccomp_rule_add(ctx, 0x50001, number, 0) == 0,
                    f'Cannot deny {name!r}')
        require(lib.seccomp_export_bpf(ctx, file.fileno()) == 0, 'seccomp export')
        file.seek(0)
    finally:
        lib.seccomp_release(ctx)


def render(engine, args, row, folder):
    _, sha, x, y, _, _, width, height = row
    with tempfile.TemporaryFile() as filt:
        block_network(filt)
        command = ['timeout', '--kill-after=5', '150', 'bwrap', '--clearenv', '--setenv', 'PATH', '/usr/bin',
                   '--ro-bind', '/usr', '/usr', '--symlink', 'usr/lib', '/lib',
                   '--symlink', 'usr/lib64', '/lib64', '--ro-bind', '/etc/fonts', '/etc/fonts',
                   '--ro-bind', '/etc/ghostscript', '/etc/ghostscript',
                   '--ro-bind', '/var/cache/fontconfig', '/var/cache/fontconfig',
                   '--proc', '/proc', '--dev', '/dev', '--tmpfs', '/tmp',
                   '--die-with-parent', '--new-session', '--seccomp', str(filt.fileno()),
                   '--ro-bind', args.corpus/'inputs'/sha, '/input.ps',
                   '--bind', folder, '/out', '--chdir', '/tmp']
        limits = ['--', 'prlimit', '--cpu=90', '--fsize=300001024']
        if engine == 'jvm':
            for src, dst in [(args.jdk, '/jdk'), (args.build/'classes', '/classes'),
                             (args.build/'lib', '/libjars'), (args.corpus/'faces.bin', '/faces.bin'),
                             (args.corpus/'grid.bin', '/grid.bin')]:
                command += ['--ro-bind', src, dst]
            command += limits + ['--', '/jdk/bin/java', '--add-modules', 'jdk.incubator.vector',
                                 '-Xms64m', '-Xmx768m', '-XX:ActiveProcessorCount=1',
                                 '-Djava.awt.headless=true', '-cp', '/classes:/libjars/*',
                                 'Ppm600', str(x), str(y), str(width), str(height)]
        else:
            command += limits + ['--as=1000000000', '--', 'gs', '-q', '-dSAFER', '-dBATCH',
                                 '-dNOPAUSE', '-dFIXEDMEDIA', '-dFirstPage=1', '-dLastPage=1',
                                 '-dNumRenderingThreads=1', '-sDEVICE=ppmraw', '-dGraphicsAlphaBits=4',
                                 '-dTextAlphaBits=4', '-r600', f'-g{width}x{height}',
                                 '-sOutputFile=/out/page.ppm', '-c', f'{-x} {-y} translate',
                                 '-f', '/input.ps', '-c', 'showpage']
        with tempfile.TemporaryFile() as log:
            before = resource.getrusage(resource.RUSAGE_CHILDREN)
            start = time.perf_counter_ns()
            with subprocess.Popen(command, pass_fds=(filt.fileno(),), stdin=subprocess.DEVNULL,
                                  stdout=subprocess.DEVNULL, stderr=log) as proc:
                try:
                    code = proc.wait()
                finally:
                    if proc.poll() is None:
                        proc.kill()
            wall = time.perf_counter_ns() - start
            after = resource.getrusage(resource.RUSAGE_CHILDREN)
            log.seek(0)
            require(code == 0, f'{engine} row {row[0]} code {code}: {log.read(400)!r}')
            cpu = (after.ru_utime-before.ru_utime) + (after.ru_stime-before.ru_stime)
            return wall, round(cpu*1e9)


def header(src, width, height):
    require(src.readline(80).strip() == b'P6', 'Expected RGB PPM')
    size = src.readline(256)
    while size.startswith(b'#'):
        size = src.readline(256)
    require(size.split() == [str(width).encode(), str(height).encode()], 'Invalid size')
    require(src.readline(80).strip() == b'255', 'Expected eight-bit channels')


def compare(gs, jvm, width, height):
    error = ink = painted = 0
    size = 3*width*height
    with gs.open('rb') as ref, jvm.open('rb') as test:
        for stream in (ref, test):
            header(stream, width, height)
        while size:
            n = min(size, 1024*1024)
            x, y = [np.frombuffer(src.read(n), dtype=np.uint8) for src in (ref, test)]
            require(x.size == y.size == n, 'Short RGB data')
            error += int(np.abs(np.subtract(x, y, dtype=np.int16)).sum())
            ink += 255*n-int(x.sum())
            painted += 255*n-int(y.sum())
            size -= n
        require(not ref.read(1) and not test.read(1), 'Extra bytes after page')
    mae = error/(765*width*height)
    passed = ink > 0 and painted > 0 and error*50 <= 765*width*height and error*5 <= ink
    return error, ink, painted, mae, error/ink if ink else '', 'OK' if passed else 'MISS'


FIELDS = ('index input_sha256 x_pt y_pt width_pt height_pt width_px height_px '
          'first cpu gs_wall_ns gs_cpu_ns jvm_wall_ns jvm_cpu_ns '
          'absolute_rgb_error reference_ink actual_ink normalized_mae ink_error status').split()


def lane(args, cpu, rows):
    os.sched_setaffinity(0, {cpu})
    with (args.output/f'lane-{cpu}.tsv').open('x', newline='') as stream:
        writer = csv.writer(stream, delimiter='\t', lineterminator='\n')
        for position, row in enumerate(rows):
            order = ('gs', 'jvm') if (position + cpu) % 2 == 0 else ('jvm', 'gs')
            with tempfile.TemporaryDirectory(dir=args.output) as tmp:
                times = {}
                for engine in order:
                    folder = Path(tmp, engine)
                    folder.mkdir()
                    times[engine] = render(engine, args, row, folder)
                results = compare(Path(tmp, 'gs/page.ppm'), Path(tmp, 'jvm/page.ppm'), *row[-2:])
            writer.writerow([*row, order[0], cpu, *times['gs'], *times['jvm'], *results])
            stream.flush()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ('corpus', 'build', 'jdk', 'output'):
        parser.add_argument(key, type=Path)
    parser.add_argument('--cores', type=int, default=1)
    parser.add_argument('--smoke', type=int, help='Use only this many cases for a preflight')
    args = parser.parse_args()
    cpus = sorted(os.sched_getaffinity(0))
    require(1 <= args.cores <= len(cpus), 'Invalid number of cores')
    rows = manifest(args.corpus)
    if args.smoke is not None:
        require(0 < args.smoke <= len(rows), 'Invalid preflight size')
        rows = rows[:args.smoke]
    else:
        require(len(rows) == 1250, 'Expected 1,250 documents')
        for name, sha in PINNED.items():
            require(digest(args.corpus/name) == sha, f'Different {name} from the pinned run')
    args.output.mkdir()
    random.Random(316).shuffle(rows)
    with concurrent.futures.ProcessPoolExecutor(args.cores) as pool:
        jobs = [pool.submit(lane, args, cpu, rows[i::args.cores])
                for i, cpu in enumerate(cpus[:args.cores])]
        for job in jobs:
            job.result()
    data = []
    for path in args.output.glob('lane-*.tsv'):
        with path.open() as stream:
            data.extend(csv.reader(stream, delimiter='\t'))
    data.sort(key=lambda r: int(r[0]))
    require([int(r[0]) for r in data] == list(range(len(rows))), 'Incomplete run')
    with (args.output/'results.tsv').open('x', newline='') as stream:
        writer = csv.writer(stream, delimiter='\t', lineterminator='\n')
        writer.writerow(FIELDS)
        writer.writerows(data)
    require(all(r[-1] == 'OK' for r in data), 'Raster quality failure')


if __name__ == '__main__':
    main()
