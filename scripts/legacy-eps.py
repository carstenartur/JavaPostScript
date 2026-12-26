"""Check the frozen EPS inventory. Default to reporting. Never delete runs or logs."""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import re
import subprocess
import zipfile

root = Path(__file__).resolve().parents[1]
repo = 'carstenartur/JavaPostScript'
manifest = root / 'docs/legacy-eps.tsv'
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--archives', type=Path, help='verify local ZIP contents instead of querying GitHub')
parser.add_argument('--delete-reviewed', action='store_true', help='remove only matching legacy ZIPs from GitHub')
args = parser.parse_args()
if args.archives and args.delete_reviewed:
    parser.error('Local verification is read-only')
if hashlib.sha256(manifest.read_bytes()).hexdigest() != '70c160e3d28bc360cf5557507fb3c42a06fa30855e186b5c6aa2cea54fd354d1':
    raise SystemExit('Inventory changed')
with manifest.open(encoding='ascii') as stream:
    rows = list(csv.DictReader(stream, delimiter='\t'))
if len(rows) != 262 or len({r['artifact_id'] for r in rows}) != len(rows):
    raise SystemExit('Incomplete inventory')


def check_local():
    dvips = 0
    for row in rows:
        path = args.archives / (row['artifact_id'] + '.zip')
        if hashlib.sha256(path.read_bytes()).hexdigest() != row['sha256']:
            raise SystemExit('Digest mismatch ' + path.name)
        with zipfile.ZipFile(path) as archive:
            for name in ('matplotlib-lines.eps', 'dvips-typesetting.eps'):
                files = [member for member in archive.namelist() if Path(member).name == name]
                if not files and name.startswith('dvips'):
                    continue
                if len(files) != 1:
                    raise SystemExit('Unexpected EPS inventory ' + path.name)
                raw = archive.read(files[0])
                if name.startswith('matplotlib'):
                    if not (re.search(rb'/FontType\s+3\b', raw) and b'/FontName /DejaVuSans' in raw
                            and b'Bitstream' not in raw):
                        raise SystemExit('Unexpected font evidence ' + path.name)
                else:
                    dvips += 1
    print(len(rows), 'verified archives with Type 3 DejaVu Sans, including', dvips, 'with dvips')


def api(*args):
    return subprocess.check_output(['gh', 'api', '--hostname', 'github.com', *args])


def inventory():
    pages = json.loads(api('--paginate', '--slurp', f'repos/{repo}/actions/artifacts?per_page=100'))
    by_id = {str(a['id']): a for page in pages for a in page['artifacts']}
    matches = []
    for row in rows:
        item = by_id.get(row['artifact_id'])
        if item is None or item['expired']:
            continue
        if (item['name'] != 'eps-corpus' or str(item['workflow_run']['id']) != row['run_id']
                or item['digest'] != 'sha256:' + row['sha256']):
            raise SystemExit('Metadata mismatch ' + row['artifact_id'])
        matches.append(item['id'])
    print(len(matches), 'matching active archives in', repo)
    return matches


if args.archives:
    check_local()
else:
    active = inventory()
    if args.delete_reviewed:
        for artifact in active:
            api('--method', 'DELETE', f'repos/{repo}/actions/artifacts/{artifact}')
            print('Deleted', artifact, flush=True)
        if inventory():
            raise SystemExit('Removal incomplete')
