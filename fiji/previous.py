# SPDX-License-Identifier: MIT
"""Keep the last updater record so existing installations recognize upgrades."""
import gzip
from pathlib import Path
import re
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

BASE = 'https://carstenartur.github.io/JavaPostScript/fiji/postscript/'
site = Path(sys.argv[1])


def download(name, limit):
    with urllib.request.urlopen(BASE + name, timeout=60) as response:
        data = response.read(limit + 1)
    if len(data) > limit:
        raise ValueError('Update-site file too large')
    return data


try:
    db = download('db.xml.gz', 1024 * 1024)
except urllib.error.HTTPError as error:
    if error.code != 404:
        raise
    print('No prior JavaPostScript update site')
else:
    root = ET.fromstring(gzip.decompress(db))
    if [node.get('filename') for node in root] != ['plugins/JavaPostScript_ImageIO.jar']:
        raise ValueError('Unexpected JavaPostScript site contents')
    version = root.find('plugin/version')
    stamp = version.get('timestamp')
    if not re.fullmatch('[0-9]{14}', stamp):
        raise ValueError('Invalid JavaPostScript timestamp')
    name = 'plugins/JavaPostScript_ImageIO.jar-' + stamp
    payload = download(name, 32 * 1024 * 1024)
    if len(payload) != int(version.get('filesize')):
        raise ValueError('Truncated JavaPostScript update')
    (site / 'plugins').mkdir(parents=True, exist_ok=True)
    (site / name).write_bytes(payload)
    (site / 'db.xml.gz').write_bytes(db)
