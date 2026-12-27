"""Check external action references without depending on a YAML parser."""
from pathlib import Path
import re

count = 0
for path in sorted(Path('.github/workflows').glob('*.y*ml')):
    for line, text in enumerate(path.read_text().splitlines(), 1):
        match = re.match(r'^\s*(?:-\s*)?uses:\s*([^\s#]+)', text)
        if match:
            ref = match[1].strip("'\"")
            if ref.startswith('./'):
                continue
            if not re.fullmatch(r'[\w./-]+@[0-9a-f]{40}', ref):
                raise SystemExit(f'{path}:{line} Pin the action to a full commit SHA')
            count += 1
print(f'Checked {count} external action references')
