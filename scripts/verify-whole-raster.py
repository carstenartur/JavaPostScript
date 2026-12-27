"""Audit complete 600 dpi result streams without relaxing the first-page gate."""
import argparse
from hashlib import sha256
import json
from math import isfinite
from pathlib import Path
import sys


def audit(cases, results, manifest, root, continuous=False):
    rows = []
    previous = None
    seen = set()
    for line in cases.read_text().splitlines():
        index, page = map(int, line.split())
        if not 0 <= index < len(manifest):
            raise ValueError(f'Bad index {index}')
        if previous != index:
            if index in seen or page != 1:
                raise ValueError(f'Invalid job start {index}/{page}')
            seen.add(index)
            source = root / manifest[index].split()[0]
            if sha256(source.read_bytes()).hexdigest() != source.name:
                raise ValueError(f'Input digest mismatch at {index}')
            previous = index
        elif page != rows[-1][1]+1:
            raise ValueError(f'Missing or repeated page at {index}/{page}')
        rows.append((index, page))
    if not rows:
        raise ValueError('Empty cases')
    metrics = []
    passed = blank = 0
    with results.open() as stream:
        for (index, page), line in zip(rows, stream, strict=True):
            result = json.loads(line)
            if (result['index'], result['page']) != (index, page) or 'error' in result:
                raise ValueError(f'Bad result at {index}/{page}')
            if continuous and result.get('navigation') != ('start' if page == 1 else 'resume'):
                raise ValueError(f'Unexpected navigation at {index}/{page}')
            if 'file' in result and result['file'] != manifest[index].split()[0]:
                raise ValueError(f'Unexpected file at {index}/{page}')
            mae, ratio, mass = (result[k] for k in ('mae', 'inkError', 'mass'))
            if not (isfinite(mae) and 0 <= mae <= 1 and type(mass) is int and mass >= 0
                    and (ratio is None or isfinite(ratio) and ratio >= 0)):
                raise ValueError(f'Bad metrics at {index}/{page}')
            accepted = ratio is not None and mae <= .02 and ratio <= .2 and mass > 0
            if result['pass'] is not accepted:
                raise ValueError(f'Inconsistent pass flag at {index}/{page}')
            passed += accepted
            blank += ratio is None and mae == 0 and mass == 0
            metrics.append((mae, ratio, mass))
    summary = dict(pages=len(rows), passed=passed, matchingBlank=blank,
                   otherFailures=len(rows)-passed-blank)
    return metrics, summary


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('cases', type=Path)
    parser.add_argument('results', nargs='+', type=Path, help='one complete JSONL per runtime')
    parser.add_argument('--root', type=Path, default=Path('.'))
    parser.add_argument('--continuous', action='store_true',
                        help='require one start and only forward resumes per job')
    args = parser.parse_args()
    manifest = (args.root / '72.tsv').read_text().splitlines()
    baseline = None
    failed = False
    for path in args.results:
        metrics, summary = audit(args.cases, path, manifest, args.root, args.continuous)
        if baseline is None:
            baseline = metrics
        summary['differentMetrics'] = sum(a != b for a, b in zip(baseline, metrics, strict=True))
        print(json.dumps(dict(file=str(path), **summary)))
        failed |= summary['passed'] != summary['pages'] or summary['differentMetrics'] != 0
    sys.exit(int(failed))
