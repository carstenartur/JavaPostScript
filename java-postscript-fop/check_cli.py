"""Run with Python 3 and PyMuPDF on Linux. No files are installed in FOP."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

import pymupdf

fop, plugin = (Path(arg).resolve(strict=True) for arg in sys.argv[1:])
with zipfile.ZipFile(plugin) as jar:
    assert "META-INF/LICENSE" in jar.namelist()
    assert not any(n.startswith("org/apache/") for n in jar.namelist())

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


def run(label, width=120, data=eps, enabled=True, error=None):
    with tempfile.TemporaryDirectory() as tmp:
        base = Path(tmp)
        (base / "test.fo").write_text(fo.replace("WIDTH", str(width)), encoding="ascii")
        (base / "test.eps").write_text(data, encoding="ascii")
        result = subprocess.run(
            [fop, "-fo", "test.fo", "-pdf", "test.pdf"], cwd=tmp, timeout=30,
            env=dict(os.environ, CLASSPATH=str(plugin) if enabled else "",
                     FOP_OPTS="-Xmx256m -Djava.awt.headless=true -Duser.language=en"),
            capture_output=True, text=True)
        log = result.stdout + result.stderr
        if error:
            assert error in log, log
        else:
            assert result.returncode == 0 and "SEVERE" not in log, log
        with pymupdf.open(base / "test.pdf") as pdf:
            page = pdf[0]
            paths = page.get_drawings()
            images = page.get_image_info()
            if error:
                assert not paths and not images
            else:
                assert len(paths) == 2
                assert paths[0]["rect"] == (10, 10, 10 + width, 10 + width / 2)
                assert any(segment[0] == "c" for segment in paths[1]["items"])
                assert [(im["width"], im["height"]) for im in images] == (
                    [(2, 2)] if bitmap in data else [])
                pixels = page.get_pixmap()
                assert pixels.pixel(12, 12)[2] >= 253
                assert pixels.pixel(10 + width // 2, 10 + width // 4)[2] <= 2
        print("PASS", label)


run("no provider", enabled=False, error="no suitable loader/converter")
run("vectors")
run("half scale", width=60)
run("mixed", data=eps + bitmap)
run("invalid", data=eps + "missingOperator", error="EPS interpretation failed")
run("byte limit", data=eps + " " * 1_000_000, error="EPS input exceeds")
run("step limit", data=eps + "{} loop", error="execution limit")
