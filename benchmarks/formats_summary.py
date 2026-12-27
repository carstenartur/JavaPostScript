"""Compare two PairedFormats runs with reversed order, checking every digest."""
from pathlib import Path
from statistics import median
import sys


def load(path):
    results = {}
    for line in Path(path).read_text().splitlines():
        version, name, *fields = line.split()
        key = (name, int(version))
        if key in results or version not in ('0', '1') or len(fields) != 10:
            raise ValueError(f'Bad or duplicate sample {key}')
        results[key] = (list(map(int, fields[:6])), fields[6:])
    return results


def compare(manifest, first, second):
    names = [row.split('\t')[0] for row in Path(manifest).read_text().splitlines()]
    expected = {(name, version) for name in names for version in (0, 1)}
    runs = [load(first), load(second)]
    if not names or any(set(run) != expected for run in runs):
        raise ValueError('Missing or unexpected measurements')
    timings = []
    for name in names:
        hashes = runs[0][name, 0][1]
        if any(run[name, v][1] != hashes for run in runs for v in (0, 1)):
            raise ValueError(f'Output changed for {name}')
        for index, digest in enumerate(hashes):
            if digest == '-':
                print('Unavailable in both builds:', name, ('PNG', 'RGB', 'PDF', 'SVG')[index])
        pair = [[(runs[0][name, v][0][i] + runs[1][name, v][0][i]) / 2e6
                 for i in range(6)] for v in (0, 1)]
        timings.append((pair, hashes))
    print('Stage N base_ms new_ms saved_pct median_base_ms median_new_ms wins')
    for stage, columns, required in [('PS', [0], None), ('raster', [1], 0), ('PNG', [2], 0),
                                     ('raster+PNG', [1, 2], 0), ('RGB', [3], 1),
                                     ('PDF', [4], 2), ('SVG', [5], 3)]:
        pairs = [[sum(times[i] for i in columns) for times in pair]
                 for pair, hashes in timings if required is None or hashes[required] != '-']
        if not pairs:
            continue
        a, b = zip(*pairs)
        print(stage, len(a), round(sum(a), 2), round(sum(b), 2),
              round(100 * (1 - sum(b) / sum(a)), 1), round(median(a), 3),
              round(median(b), 3), sum(x > y for x, y in pairs))


if __name__ == '__main__':
    compare(*sys.argv[1:])
