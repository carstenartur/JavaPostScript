"""Materialize only the upstream EPS files in the manifest, outside the source tree."""
import hashlib
import json
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from time import sleep
from urllib.error import URLError
from urllib.request import urlopen


def fetch(case):
    group, item = case
    root = Path("target/eps-cases") / group["group"]
    root.mkdir(exist_ok=True, parents=True)
    url = f'https://raw.githubusercontent.com/{group["repository"]}/{group["revision"]}/{item["path"]}'
    dest = root / item["name"]
    size = item["size"]
    for attempt in range(3):
        try:
            with urlopen(url, timeout=20) as response:
                data = response.read(size + 1)
            break
        except (URLError, TimeoutError):
            if attempt == 2:
                raise
            sleep(1 + attempt)
    git_object = f"blob {len(data)}\0".encode() + data
    if len(data) != size or hashlib.sha1(git_object, usedforsecurity=False).hexdigest() != item["blob"]:
        raise ValueError(f"Unexpected upstream content for {dest}")
    dest.write_bytes(data)
    return dest


if __name__ == "__main__":
    groups = json.loads(Path(__file__).with_name("cases.json").read_text())
    with ThreadPoolExecutor(max_workers=4) as pool:
        files = set(pool.map(fetch, ((g, f) for g in groups for f in g["files"])))
    if len(files) != 30 or files != set(Path("target/eps-cases").rglob("*.eps")):
        raise ValueError("Missing or stale EPS files. Remove target/eps-cases and fetch again.")
    print("Verified 30 upstream Git objects at pinned revisions")
