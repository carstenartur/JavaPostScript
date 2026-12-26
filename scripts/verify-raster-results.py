"""Check the frozen 1,000-file browser acceptance criteria across JSONL shards."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import statistics

parser = argparse.ArgumentParser()
parser.add_argument('shards', type=Path, nargs='+')
args = parser.parse_args()
sources = [row.split()[0] for row in Path('72.tsv').read_text().splitlines()]
if len(sources) != 1000 or len({Path(s).name for s in sources}) != 1000:
    parser.error('Expected 1,000 distinct source digests')
seen = set()
passed = 0
times = []
for shard in args.shards:
    with shard.open() as stream:
        for line in stream:
            result = json.loads(line)
            index = result['index']
            if type(index) is not int or index in seen or not 0 <= index < len(sources):
                parser.error(f'Duplicate or invalid index {index}')
            seen.add(index)
            source = Path(sources[index])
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
print(f'{passed}/1000 within tolerance, {len(times)-passed} outside, {1000-len(times)} errors')
if times:
    print(f'Median {statistics.median(times):.2f} ms, p95 {sorted(times)[math.ceil(.95*len(times))-1]:.2f} ms')
if passed < 995:
    raise SystemExit(1)
