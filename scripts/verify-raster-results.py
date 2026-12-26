"""Verify first-page results, optionally requiring all 1,000 + 250 to pass."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import statistics

parser = argparse.ArgumentParser()
parser.add_argument('shards', type=Path, nargs='+')
parser.add_argument('--extra', type=Path, help='directory with the additional 250 inputs and 72.tsv')
parser.add_argument('--extra-shards', type=Path, nargs='+')
args = parser.parse_args()
if bool(args.extra) != bool(args.extra_shards):
    parser.error('Supply --extra and --extra-shards together')
digests = set()


def verify(root, expected, shards):
    sources = [row.split()[0] for row in (root / '72.tsv').read_text().splitlines()]
    if len(sources) != expected or len({Path(s).name for s in sources}) != expected:
        parser.error(f'Expected {expected} distinct source digests')
    seen = set()
    passed = 0
    times = []
    for shard in shards:
        with shard.open() as stream:
            for line in stream:
                result = json.loads(line)
                index = result['index']
                if type(index) is not int or index in seen or not 0 <= index < len(sources):
                    parser.error(f'Duplicate or invalid index {index}')
                seen.add(index)
                if result.get('page',1) != 1:
                    parser.error(f'Expected the first page at {index}')
                source = root / sources[index]
                if source.name in digests:
                    parser.error(f'Repeated digest at {index}')
                digests.add(source.name)
                if result['file'] != sources[index] or hashlib.sha256(source.read_bytes()).hexdigest() != source.name:
                    parser.error(f'Wrong input at {index}')
                if 'error' in result:
                    if result['pass']:
                        parser.error(f'Failure marked as a pass at {index}')
                    continue
                mae, ratio, mass, ms = (result[k] for k in ('mae', 'inkError', 'mass', 'ms'))
                if not all(type(v) in (float, int) and math.isfinite(v) and v >= 0 for v in (mae, ratio, mass, ms)):
                    parser.error(f'Invalid measurement at {index}')
                accepted = mae <= .02 and ratio <= .20 and mass > 0
                if result['pass'] is not accepted:
                    parser.error(f'Inconsistent pass flag at {index}')
                passed += accepted
                times.append(ms)
    if len(seen) != len(sources):
        parser.error(f'Incomplete run with {len(seen)} results')
    return passed, times


passed, times = verify(Path('.'), 1000, args.shards)
total = 1000
minimum = 995
if args.extra:
    extra_passed, extra_times = verify(args.extra, 250, args.extra_shards)
    passed += extra_passed
    times.extend(extra_times)
    total = minimum = 1250
print(f'{passed}/{total} within tolerance, {len(times)-passed} outside, {total-len(times)} errors')
if times:
    print(f'Median {statistics.median(times):.2f} ms, p95 {sorted(times)[math.ceil(.95*len(times))-1]:.2f} ms')
if passed < minimum:
    raise SystemExit(1)
