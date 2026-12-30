"""Compare two check-raster-corpus.py --pixel-hashes runs at identical settings.

Use the same manifest, strip height, fonts, engine type and CPU budget.
Example: python3 scripts/compare-raster-runs.py old.jsonl new.jsonl \
    --expected-count 1250 --max-slowdown 10

The limit applies to the sum of render times. The median is informational.
Each input must contain one result per distinct document and page.
"""
import argparse
import json
import math
from pathlib import Path
import re
import statistics


def measurement(value):
    return type(value) in (int, float) and math.isfinite(value) and value >= 0


def load(path, count):
    results = {}
    files = {}
    with path.open(encoding='utf-8') as stream:
        for line, text in enumerate(stream, 1):
            where = f'{path}:{line}'
            row = json.loads(text)
            if not isinstance(row, dict):
                raise ValueError(f'{where}: expected a JSON object')
            index, name, page = row.get('index'), row.get('file'), row.get('page')
            if (type(index) is not int or index < 0 or type(page) is not int or page < 1
                    or not isinstance(name, str) or not name.strip()
                    or files.setdefault(index, name) != name):
                raise ValueError(f'{where}: invalid document or page')
            if (index, page) in results:
                raise ValueError(f'{where}: duplicate page')
            sha = row.get('sha')
            if not isinstance(sha, str) or not re.fullmatch('[0-9a-f]{64}', sha):
                raise ValueError(f'{where}: expected SHA-256 from --pixel-hashes')
            if (row.get('pass') is not True or 'error' in row or row.get('blankReference')
                    or not all(measurement(row.get(k)) for k in ('mae', 'inkError', 'mass'))
                    or row['mae'] > .02 or row['inkError'] > .20 or row['mass'] == 0):
                raise ValueError(f'{where}: failed reference comparison')
            if (not all(measurement(row.get(k)) for k in ('ms', 'openMs', 'bandMs'))
                    or not math.isclose(row['ms'], row['openMs'] + row['bandMs'], abs_tol=1e-6)):
                raise ValueError(f'{where}: invalid render timing')
            results[index, page] = name, sha, row['ms']
    if len(results) != count:
        raise ValueError(f'{path}: expected {count} pages, got {len(results)}')
    return results


def durations(results):
    times = [ms for _, _, ms in results.values()]
    total = math.fsum(times)
    if total <= 0:
        raise ValueError('Total render time must be positive')
    return total, statistics.median(times)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('baseline', type=Path)
    parser.add_argument('candidate', type=Path)
    parser.add_argument('--expected-count', type=int, required=True, help='expected number of distinct pages')
    parser.add_argument('--max-slowdown', type=float, help='maximum percentage increase in total render time')
    args = parser.parse_args()
    if args.expected_count < 1:
        parser.error('--expected-count must be positive')
    if args.max_slowdown is not None and not measurement(args.max_slowdown):
        parser.error('--max-slowdown must be a finite nonnegative percentage')
    try:
        old, new = (load(path, args.expected_count) for path in (args.baseline, args.candidate))
        if old.keys() != new.keys() or any(old[key][0] != new[key][0] for key in old):
            parser.error('Different document indices, file names or page numbers')
        before, median_before = durations(old)
        after, median_after = durations(new)
    except (OSError, ValueError, OverflowError) as error:
        parser.error(str(error))
    changed = [key for key in old if old[key][1] != new[key][1]]
    delta = (after - before) / before * 100
    print(f'{len(old)-len(changed)}/{len(old)} identical pages')
    print(f'Total {before:.3f} -> {after:.3f} ms ({delta:+.2f}%), median {median_before:.3f} -> {median_after:.3f} ms')
    if changed:
        raise SystemExit(f'Pixel differences at (index, page), first ten: {changed[:10]}')
    if args.max_slowdown is not None and delta > args.max_slowdown and not math.isclose(delta, args.max_slowdown):
        raise SystemExit(f'Render time increase above {args.max_slowdown:g}%')


if __name__ == '__main__':
    main()
