"""Generate a two-glyph variable CFF2 and verify blend deltas in the exported path."""
from fontTools.fontBuilder import FontBuilder
from fontTools.misc.psCharStrings import T2CharString
from pathlib import Path
import os
import runpy
import subprocess
import sys
import tempfile

classpath = os.pathsep.join(("target/classes", Path("target/core.cp").read_text().strip()))
api = runpy.run_path("scripts/instance-font.py")
builder = FontBuilder(1000, isTTF=False)
builder.setupGlyphOrder([".notdef", "triangle"])
builder.setupCharacterMap({65: "triangle"})
builder.setupHorizontalMetrics({".notdef": (500, 0), "triangle": (800, 0)})
builder.setupHorizontalHeader(ascent=800, descent=-200)
builder.setupNameTable({"familyName": "Synthetic", "styleName": "Regular"})
builder.setupOS2()
builder.setupPost()
builder.setupFvar([("wght", 100, 400, 900, "Weight")], [])
program = [0, "vsindex", 0, 0, "rmoveto", 500, 200, 1, "blend",
           0, -250, -100, 1, "blend", 700, "rlineto"]
builder.setupCFF2({".notdef": T2CharString(program=[]), "triangle": T2CharString(program=program)},
                  regions=[{"wght": (0, 1, 1)}])
raw = api["resource"](builder.font)
with tempfile.TemporaryDirectory() as folder:
    source = Path(folder) / "instance.ps"
    pdf = source.with_suffix(".pdf")
    for weight, right in [(100, 15), (400, 15), (650, 16), (900, 17)]:
        resource = raw.replace("/CIDMap 0", f"/CIDMap 0 /VariationAxes << /wght {weight} >>")
        source.write_text(resource + "\n/F /Identity-H [/Instance] composefont 10 scalefont setfont "
                          "10 10 moveto <0001> show showpage")
        subprocess.run(["java", "-cp", classpath, "io.github.carstenartur.postscript.render.PsPdfCli",
                        source, pdf, "40", "40"], check=True, timeout=30)
        expected = f"10 10 m\n{right} 10 l\n{(10+right)/2:g} 17 l\nh\nf".encode()
        if expected not in pdf.read_bytes():
            raise RuntimeError(f"Incorrect CFF2 blend at {weight}")
        print("PASS CFF2", weight)
    if "--browser" in sys.argv:
        subprocess.run(["npm", "run", "test:browser"], cwd="browser", check=True, timeout=90,
                       env={**os.environ, "POSTSCRIPT_TEST_INSTANCE": str(source)})
