"""Audit the fixed SVG first-page comparison. Exits 1 for any failed document."""
import csv
import hashlib
import json
from pathlib import Path
import sys
from collections import Counter

manifest = Path('72.tsv')
if hashlib.sha256(manifest.read_bytes()).hexdigest() != '19aba0ea29ce8916937e36cb3c90f27064af37cd6b352a855a56c28eb8d514f3':
    raise ValueError('Different source list, order or geometry')
rows = [line.split() for line in manifest.read_text().splitlines()]
engines = ('java', 'js', 'wasm')
results = {}
for path in sys.argv[1:]:
    for line in Path(path).read_text().splitlines():
        record = json.loads(line)
        index = record['index']
        if type(index) is not int or index in results or not 0 <= index < 1250:
            raise ValueError(f'Invalid index {index}')
        source, x, y, w, h = rows[index]
        width, height = (int(w)*25+2)//3, (int(h)*25+2)//3
        if (record['file'],record['page'],record['width'],record['height']) != (source,1,width,height):
            raise ValueError(f'Source or device mismatch at {index}')
        if hashlib.sha256(Path(source).read_bytes()).hexdigest() != Path(source).name:
            raise ValueError(f'Input checksum mismatch at {index}')
        maximum = width*height*765
        ink = None
        for key in engines:
            value = record[key]
            if 'error' in value:
                if value['pass'] is not False or not value['error']:
                    raise ValueError(f'Unreported failure at {index}')
                continue
            if ink is not None and ink != value['ink']:
                raise ValueError(f'Different reference at {index}')
            ink, error, mass = value['ink'], value['errorSum'], value['mass']
            if not all(type(v) is int and 0 <= v <= maximum for v in (ink,error,mass)):
                raise ValueError(f'Invalid RGB sum at {index}')
            if error < abs(ink-mass) or error > ink+mass or value['bytes'] <= 0:
                raise ValueError(f'Impossible metric at {index}')
            mae = error/maximum
            accepted = ink>0 and mass>0 and mae<=.02 and error<=ink*.2
            if value['pass'] is not accepted or value['mae'] != mae or value['inkError'] != (error/ink if ink else None):
                raise ValueError(f'Wrong threshold or metric at {index}')
            if key not in value['sharedWith'] or any(record[k]!=value for k in value['sharedWith']):
                raise ValueError(f'Inconsistent SVG comparison at {index}')
        results[index] = record
if len(results) != 1250:
    raise ValueError(f'Incomplete corpus, received {len(results)} records')
with open('svg-results.csv','w',newline='',encoding='utf-8-sig') as output:
    writer = csv.writer(output, delimiter=';')
    columns = ('pass','mae','inkError','errorSum','ink','mass','bytes','error')
    writer.writerow(['index','sha256','page','engine','width','height',*columns])
    for index,record in sorted(results.items()):
        for engine in engines:
            writer.writerow([index,Path(record['file']).name,1,engine,record['width'],record['height'],
                             *(record[engine].get(k,'') for k in columns)])
for engine in engines:
    counts = Counter('error' if 'error' in r[engine] else 'pass' if r[engine]['pass'] else 'outside'
                     for r in results.values())
    print(engine,dict(counts))
    print('1000 + 250:',*(sum(results[i][engine]['pass'] for i in subset)
                          for subset in (range(1000),range(1000,1250))))
passed = sum(all(r[k]['pass'] for k in engines) for r in results.values())
print('All engines:',passed,'of',len(results))
sys.exit(int(passed != 1250))
