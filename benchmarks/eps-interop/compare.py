"""Matched single-core EPS-to-PDF comparison. Run from the repository root."""
import hashlib
import json
import os
import platform
import resource
import select
import statistics
import subprocess
import sys
import tarfile
import time
from contextlib import ExitStack, contextmanager
from pathlib import Path
from tempfile import TemporaryDirectory

from quality import ALPHA_TOLERANCE, DPI, INK_TOLERANCE, assess, raster, reference

HERE = Path(__file__).resolve().parent
RELEASE = ('https://github.com/corca-ai/wasmtex/releases/download/'
           'snapshot-29a859720813614a/wasmtex-eps-converter-0.1.0.tgz')
SHA256 = '29a859720813614a0c89c61495fb57b7fc22233131669a98d2e1009e1df602ce'
ENGINES = ('WasmTex', 'JavaPostScript')
ORDER = 'ABBABAAB'
CPU_SECONDS = 4
RSS_KIB = 512 * 1024
WALL_SECONDS = 6


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def prepare(work):
    archive = work / 'converter.tgz'
    subprocess.run(['curl', '--fail', '--location', '--silent', '--show-error',
                    '--proto', '=https', '--max-time', '45', '--max-filesize', '10000000',
                    '-o', str(archive), RELEASE], check=True)
    if digest(archive) != SHA256:
        raise ValueError('Unexpected WasmTex EPS package digest')
    # Extract the module and its assets only. No package scripts or native builds.
    runtime = work / 'package'
    with tarfile.open(archive, 'r:gz') as package:
        for entry in package:
            parts = Path(entry.name).parts
            if (not entry.isfile() or '..' in parts or len(parts) < 2 or
                    parts[0] != 'package' or parts[1] not in ('package.json', 'dist', 'assets')):
                continue
            path = work / entry.name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(package.extractfile(entry).read())
    return runtime


def limits():
    resource.setrlimit(resource.RLIMIT_CPU, (CPU_SECONDS, CPU_SECONDS))
    resource.setrlimit(resource.RLIMIT_CORE, (0, 0))


def receive(proc):
    deadline = time.monotonic() + WALL_SECONDS
    status = Path(f'/proc/{proc.pid}/status')
    while time.monotonic() < deadline:
        if status.exists():
            for line in status.read_text().splitlines():
                if line.startswith('VmHWM:') and int(line.split()[1]) > RSS_KIB:
                    raise ValueError('Worker RSS limit exceeded')
        if not select.select([proc.stdout], [], [], 0.05)[0]:
            continue
        data = proc.stdout.readline(4096)
        if not data:
            raise ValueError(f'Worker exited early ({proc.poll()})')
        if data.startswith(b'sample '):
            sample = json.loads(data[7:])
            if sample.get('maxRssKiB', 0) > RSS_KIB:
                raise ValueError('Worker RSS limit exceeded')
            return sample
    raise TimeoutError('Worker response timed out')


@contextmanager
def worker(engine, source, runtime, work):
    cmd = ['node', '--max-old-space-size=256', HERE / 'conversion.mjs', engine, source, runtime, work]
    with subprocess.Popen(cmd, preexec_fn=limits, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          bufsize=0) as proc:
        try:
            if not receive(proc).get('ready'):
                raise ValueError(f'Could not start {engine}')
            yield proc
        finally:
            proc.kill()


def measure(source, runtime, work):
    stats = {engine: {'warm': [], 'measured': []} for engine in ENGINES}
    with ExitStack() as stack:
        workers = {engine: stack.enter_context(worker(engine, source, runtime, work))
                   for engine in ENGINES}
        for phase, order in [('warm', ORDER), ('measured', ORDER * 2)]:
            for side in order:
                engine = ENGINES[0] if side == 'A' else ENGINES[1]
                row, proc = stats[engine], workers[engine]
                if 'error' in row:
                    continue
                try:
                    proc.stdin.write(b'warm\n' if phase == 'warm' else b'measure\n')
                    item = receive(proc)
                    if 'error' in item:
                        raise ValueError(item['error'])
                    if min(item['cpuUs'], item['wallUs']) <= 0:
                        raise ValueError('Unavailable timing')
                    row[phase].append(item)
                except (ValueError, OSError) as exc:
                    row['error'] = str(exc)
                    proc.kill()
    return stats


def evaluate(source, runtime, work):
    stats = measure(source, runtime, work)
    try:
        expected = reference(source, work)
    except (ValueError, OSError, subprocess.TimeoutExpired) as exc:
        for row in stats.values():
            row['oracleError'] = True
            row.setdefault('error', f'Reference failure: {exc}')
        return stats
    for row in stats.values():
        if 'error' in row:
            continue
        try:
            outputs = sorted({sample['sha256'] for sample in row['measured']})
            checks = {key: assess(expected, raster(work / (key + '.pdf'))) for key in outputs}
            row['checks'] = checks
            row['valid'] = all(check['valid'] for check in checks.values())
            row['cpuUs'] = statistics.median(sample['cpuUs'] for sample in row['measured'])
            row['wallUs'] = statistics.median(sample['wallUs'] for sample in row['measured'])
            row['peakRssKiB'] = max(sample['maxRssKiB'] for sample in row['measured'])
        except (ValueError, OSError, subprocess.TimeoutExpired) as exc:
            row['error'] = str(exc)
    return stats


def describe(row):
    if 'error' in row:
        return 'ERROR ' + ' '.join(row['error'].split()).replace('|', '/')[:90]
    checks = list(row['checks'].values())
    for check in checks:
        if 'error' in check:
            return check['error']
    alpha = max(c['alphaError'] for c in checks)
    ink = max(c['inkError'] for c in checks)
    label = 'pass' if row['valid'] else 'DIFF'
    return f"{label} {row['cpuUs']:.1f} µs ({alpha:.3f}, {ink:.3f})"


def report(cases):
    lines = ['# EPS conversion comparison', '',
             'Medians of eight CPU samples per input after four warmups. '
             'Parentheses give worst alpha and ink errors. Only two passing outputs form a pair.',
             '', '| File | WasmTex | JavaPostScript |', '|---|---|---|']
    for case in cases:
        cells = [describe(case['results'][e]) for e in ENGINES]
        lines.append('| ' + case['file'] + ' | ' + ' | '.join(cells) + ' |')
    lines.extend(['', 'B/A is the geometric mean of paired median CPU ratios. '
                  'Values below 1 favor JavaPostScript.', '',
                  '| Set | Inputs | WasmTex pass | JavaPostScript pass | Pairs | CPU B/A |',
                  '|---|---:|---:|---:|---:|---:|'])
    groups = sorted({c['file'].split('/')[0] for c in cases})
    for group in groups + ['All']:
        selected = [c['results'] for c in cases if group == 'All' or c['file'].startswith(group + '/')]
        counts = [sum(bool(s[e].get('valid')) for s in selected) for e in ENGINES]
        ratios = [s['JavaPostScript']['cpuUs'] / s['WasmTex']['cpuUs'] for s in selected
                  if all(s[e].get('valid') for e in ENGINES)]
        ratio = f'{statistics.geometric_mean(ratios):.4f}' if ratios else '—'
        lines.append(f'| {group} | {len(selected)} | {counts[0]} | {counts[1]} | {len(ratios)} | {ratio} |')
    paired = [c['results'] for c in cases if all(c['results'][e].get('valid') for e in ENGINES)]
    if paired and all('wallUs' in row[e] for row in paired for e in ENGINES):
        lines.extend(['', 'Matched cases only. CPU and elapsed times are medians of file medians.',
                      'RSS includes the Node process. Output is the median of per-file median PDF sizes.',
                      '', '| Engine | CPU µs | Elapsed µs | Max RSS MiB | PDF bytes |',
                      '|---|---:|---:|---:|---:|'])
        for e in ENGINES:
            cpu = statistics.median(row[e]['cpuUs'] for row in paired)
            wall = statistics.median(row[e]['wallUs'] for row in paired)
            rss = max(row[e]['peakRssKiB'] for row in paired) / 1024
            size = statistics.median(statistics.median(m['bytes'] for m in row[e]['measured']) for row in paired)
            lines.append(f'| {e} | {cpu:.1f} | {wall:.1f} | {rss:.1f} | {size:g} |')
    return '\n'.join(lines) + '\n'


def main(source, output):
    fixtures = sorted(source.rglob('*.eps'))
    for group, count in [('cassandra', 18), ('visicut', 10), ('science', 2)]:
        if sum(p.relative_to(source).parts[0] == group for p in fixtures) != count:
            raise ValueError(f'Expected {count} {group} EPS samples')
    if len(fixtures) != 30:
        raise ValueError('Unexpected extra EPS samples')
    output.mkdir(parents=True, exist_ok=True)
    cpu = min(os.sched_getaffinity(0))
    os.sched_setaffinity(0, {cpu})
    cases = []
    data = {'release': RELEASE, 'sha256': SHA256, 'commit': os.getenv('GITHUB_SHA'),
            'javaPostScriptSha256': digest(HERE.parents[1] / 'browser/dist/postscript.wasm'),
            'platform': platform.platform(), 'cpu': cpu, 'cpuSecondsPerEngineAndFile': CPU_SECONDS,
            'rssLimitKiB': RSS_KIB, 'wallSecondsPerResponse': WALL_SECONDS,
            'node': subprocess.check_output(['node', '-v'], text=True).strip(),
            'ghostscript': subprocess.check_output(['gs', '--version'], text=True).strip(),
            'dpi': DPI, 'alphaTolerance': ALPHA_TOLERANCE, 'inkTolerance': INK_TOLERANCE,
            'engines': ENGINES, 'warm': ORDER, 'measure': ORDER * 2, 'cases': cases}
    print(json.dumps(data), flush=True)
    with TemporaryDirectory() as tmp:
        runtime = prepare(Path(tmp))
        data['wasmTexSha256'] = digest(runtime / 'assets/stet_bg.wasm')
        for fixture in fixtures:
            name = fixture.relative_to(source).as_posix()
            with TemporaryDirectory(dir=tmp) as work:
                results = evaluate(fixture, runtime, Path(work))
            cases.append({'file': name, 'sha256': digest(fixture), 'results': results})
            (output / 'summary.json').write_text(json.dumps(data, indent=2) + '\n', encoding='utf8')
    markdown = report(cases)
    (output / 'compare.md').write_text(markdown, encoding='utf8')
    print(markdown)
    if any(c['results'][ENGINES[0]].get('oracleError') for c in cases):
        raise SystemExit('One or more reference renders failed. Inspect summary.json.')
    if not any(all(c['results'][e].get('valid') for e in ENGINES) for c in cases):
        raise SystemExit('No jointly validated EPS conversions')


if __name__ == '__main__':
    main(*map(Path, sys.argv[1:]))
