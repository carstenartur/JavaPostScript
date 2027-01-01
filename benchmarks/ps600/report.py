# SPDX-License-Identifier: MIT
"""Recompute the image gates, compare the frozen measurements and summarize cold cost."""
import argparse
import csv
import hashlib
import json
import math
from pathlib import Path
import statistics

# SHA-256 over these 11 columns in index order, tabs and a trailing LF per row.
# Taken from the previous 600 dpi regression evidence archived with PR #316.
QUALITY_COLUMNS = ('index input_sha256 x_pt y_pt width_pt height_pt width_px height_px '
                   'absolute_rgb_error reference_ink actual_ink').split()
BASELINE = 'fded1a28f4690aa64bf1b86545d51005334660e4dbf4e07f2cb660722420e3cf'


def require(condition, message):
    if not condition:
        raise ValueError(message)


def summarize(rows):
    n = len(rows)
    require(n and len({row['input_sha256'] for row in rows}) == n, 'Empty or duplicate inputs')
    checksum = hashlib.sha256()
    pixels = passed = exact = 0
    maes, relative = [], []
    for index, row in enumerate(rows):
        require(int(row['index']) == index, f'Unexpected index {index}')
        require(row['first'] in ('gs', 'jvm'), f'Unknown order {index}')
        checksum.update(('\t'.join(row[key] for key in QUALITY_COLUMNS) + '\n').encode('ascii'))
        for dim in ('width', 'height'):
            points = int(row[dim+'_pt'])
            require(points > 0 and int(row[dim+'_px']) == (points*25+2)//3, f'Wrong box {index}')
        count = int(row['width_px']) * int(row['height_px'])
        e, ref, out = (int(row[key]) for key in QUALITY_COLUMNS[-3:])
        require(0 <= min(out, ref) <= max(out, ref) <= count*765, f'Invalid ink {index}')
        require(abs(out-ref) <= e <= min(ref+out, 765*count), f'Impossible RGB error {index}')
        mae = e/(count*765)
        require(float(row['normalized_mae']) == mae, f'MAE {index}')
        if ref:
            require(float(row['ink_error']) == e/ref, f'Ink error {index}')
            relative.append(e/ref)
        else:
            require(row['ink_error'] == '', f'Expected undefined ink error {index}')
        ok = ref > 0 and out > 0 and e*50 <= 765*count and e*5 <= ref
        require(row['status'] == ('OK' if ok else 'MISS'), f'Incorrect result {index}')
        passed += ok
        exact += ok and e == 0
        pixels += count
        maes.append(mae)
    result = dict(pairs=n, pixels=pixels, passed=passed, exact=exact,
                  mean_page_mae=statistics.fmean(maes), maximum_mae=max(maes),
                  maximum_ink_error=max(relative, default=None), quality_sha256=checksum.hexdigest(),
                  same_quality_columns_as_pr316=checksum.hexdigest() == BASELINE)
    for clock in ('cpu', 'wall'):
        costs = {}
        for engine in ('gs', 'jvm'):
            values = [int(row[f'{engine}_{clock}_ns']) for row in rows]
            require(min(values) > 0, 'Nonpositive duration')
            costs[engine] = values
            result[engine+'_'+clock] = dict(sum_s=sum(values)/1e9,
                median_ms=statistics.median(values)/1e6,
                p95_ms=sorted(values)[math.ceil(.95*n)-1]/1e6)
        ratios = [a/b for a, b in zip(costs['jvm'], costs['gs'])]
        result['jvm_over_gs_'+clock] = dict(total=sum(costs['jvm'])/sum(costs['gs']),
                                              median_pair=statistics.median(ratios),
                                              jvm_faster=sum(x < 1 for x in ratios))
        for first in ('gs', 'jvm'):
            paired = [x for x, row in zip(ratios, rows) if row['first'] == first]
            if paired:
                result['jvm_over_gs_'+clock][first+'_first'] = {
                    'pairs': len(paired), 'median': statistics.median(paired)}
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('tsv', type=Path)
    parser.add_argument('--require-baseline', action='store_true',
                        help='Fail if any of the archived quality columns changed')
    args = parser.parse_args()
    with args.tsv.open(encoding='ascii') as stream:
        result = summarize(list(csv.DictReader(stream, delimiter='\t')))
    print(json.dumps(result, indent=2))
    if args.require_baseline and not result['same_quality_columns_as_pr316']:
        raise SystemExit('Different sample or error measurements from PR #316')
    if result['pairs'] != result['passed']:
        raise SystemExit('Incomplete image quality pass')
