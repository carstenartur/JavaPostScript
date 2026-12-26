"""Construct an original synthetic variable triangle and exercise the real JVM renderer."""
import io
import os
import sys
from pathlib import Path
import re
import runpy
import subprocess
import tempfile
from fontTools.ttLib import TTFont, newTable
from fontTools.ttLib.tables._f_v_a_r import Axis
from fontTools.ttLib.tables.TupleVariation import TupleVariation

api = runpy.run_path("scripts/instance-font.py")
fixture = Path("browser/vertical-fixture.ps").read_text()
font = TTFont(io.BytesIO(bytes.fromhex(re.search(r"sfnts \[<(.*?)>", fixture)[1])))
axis = Axis()
axis.axisTag, axis.minValue, axis.defaultValue, axis.maxValue = "wght", 100, 400, 900
axis.axisNameID = font["name"].addName("Weight")
font["fvar"] = newTable("fvar")
font["fvar"].axes = [axis]
font["gvar"] = newTable("gvar")
delta = [(0, 0), (200, 0), (100, 0), (0, 0), (200, 0), (0, 0), (0, 0)]
font["gvar"].variations = {".notdef": [], "triangle": [TupleVariation({"wght": (0, 1, 1)}, delta)]}
with tempfile.TemporaryDirectory() as folder:
    root = Path(folder)
    font.save(root / "test.ttf")
    font = TTFont(root / "test.ttf")
    for args, width in [([], 600), (["wght=650"], 700), (["wght=900"], 800)]:
        static = api["instance"](font, args)
        if static["hmtx"]["triangle"][0] != width or static["glyf"]["triangle"].coordinates[1][0] != width-100:
            raise RuntimeError("Incorrect outline or advance")
        source = root / "instance.ps"
        source.write_text(api["resource"](static) + "\n/F /Identity-H [/Instance] composefont 10 scalefont setfont "
                          f"<0001> stringwidth pop {width/100} sub abs .01 gt {{badwidth}} if "
                          "10 10 moveto <0001> show showpage")
        subprocess.run(["java", "-cp", "target/classes", "io.github.carstenartur.postscript.render.PsPdfCli",
                        source, root / "test.pdf", "40", "40"], check=True, timeout=30)
        print("PASS", args, width)
    if "--browser" in sys.argv:
        subprocess.run(["npm", "run", "test:browser"], cwd="browser", check=True, timeout=90,
                       env={**os.environ, "POSTSCRIPT_TEST_INSTANCE": str(source)})
    for args in [["badx=1"], ["wght=nan"], ["wght=999"], ["wght=600", "wght=400"]]:
        try:
            api["instance"](font, args)
        except ValueError:
            continue
        raise RuntimeError("Unexpected axis acceptance")
