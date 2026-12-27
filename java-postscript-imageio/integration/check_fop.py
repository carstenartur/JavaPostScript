"""Check both provider orders with stock Apache FOP. Requires Python 3 and PyMuPDF."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile

import pymupdf

launcher, converter, reader, *extra = [Path(arg).resolve(strict=True) for arg in sys.argv[1:]]
fo = """<fo:root xmlns:fo="http://www.w3.org/1999/XSL/Format">
<fo:layout-master-set><fo:simple-page-master master-name="p" margin="10pt"
 page-width="180pt" page-height="100pt"><fo:region-body/></fo:simple-page-master>
</fo:layout-master-set><fo:page-sequence master-reference="p">
<fo:flow flow-name="xsl-region-body"><fo:block line-height="0pt" font-size="0pt">
<fo:external-graphic src="url(test.eps)" content-width="WIDTHpt"/>
</fo:block></fo:flow></fo:page-sequence></fo:root>"""
eps = """%!PS-Adobe-3.0 EPSF-3.0
%%BoundingBox: -5 10 115 70
%%EndComments
0 0 1 setrgbcolor -5 10 120 60 rectfill
1 1 0 setrgbcolor 55 40 15 0 360 arc fill
"""
bitmap = """-5 10 translate 10 10 scale 2 2 8 [2 0 0 -2 0 2]
<FF000000FF000000FFFFFFFF> false 3 colorimage"""


def render(jars, width, mixed):
    with tempfile.TemporaryDirectory() as tmp:
        base = Path(tmp)
        (base / "test.fo").write_text(fo.replace("WIDTH", str(width)), encoding="ascii")
        (base / "test.eps").write_text(eps + (bitmap if mixed else ""), encoding="ascii")
        result = subprocess.run(
            [launcher, "-fo", "test.fo", "-pdf", "test.pdf"], cwd=tmp, timeout=30,
            env=dict(os.environ, CLASSPATH=os.pathsep.join(map(str, jars)),
                     FOP_OPTS="-Xmx256m -Djava.awt.headless=true -Duser.language=en"),
            capture_output=True, text=True)
        log = result.stdout + result.stderr
        assert result.returncode == 0 and "SEVERE" not in log, log
        with pymupdf.open(base / "test.pdf") as pdf:
            page = pdf[0]
            paths = page.get_drawings()
            images = page.get_image_info()
            assert len(paths) == 2, (paths, images)
            assert paths[0]["rect"] == (10, 10, 10 + width, 10 + width / 2)
            assert any(segment[0] == "c" for segment in paths[1]["items"])
            assert [(im["width"], im["height"]) for im in images] == (
                [(2, 2)] if mixed else [])
            return page.get_pixmap(matrix=pymupdf.Matrix(3, 3)).samples


for width, mixed in [(120, False), (60, False), (120, True)]:
    baseline = render([converter], width, mixed)
    for order in [[reader, converter], [converter, reader]]:
        assert render(order + extra, width, mixed) == baseline
        print("PASS", width, "mixed" if mixed else "vector", order[0].name, "first")
