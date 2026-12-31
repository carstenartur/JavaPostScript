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

classpath = os.pathsep.join(("target/classes", Path("target/core.cp").read_text().strip()))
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
# A dedicated metric store takes precedence over phantom deltas.
from fontTools.varLib import builder
from fontTools.ttLib.tables import otTables
regions = builder.buildVarRegionList([{"wght": (0, 1, 1)}], ["wght"])
for tag, amount in [("HVAR", 200), ("VVAR", 100)]:
    table = newTable(tag)
    table.table = getattr(otTables, tag)()
    table.table.Version = 0x10000
    table.table.VarStore = builder.buildVarStore(regions, [builder.buildVarData([0], [[0], [amount]])])
    font[tag] = table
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
        subprocess.run(["java", "-cp", classpath, "io.github.carstenartur.postscript.render.PsPdfCli",
                        source, root / "test.pdf", "40", "40"], check=True, timeout=30)
        # Select the same design coordinate at runtime in the uninstanced sfnt.
        raw = api["resource"](font)
        axis_value = args[0].split("=")[1] if args else "400"
        raw = raw.replace("/CIDMap 0", f"/CIDMap 0 /VariationAxes << /wght {axis_value} >>")
        vertical = (font["vmtx"]["triangle"][0] + (width-600)/2)/100
        vertical_check = ("/V /Identity-V [/Instance] composefont 10 scalefont setfont "
                          f"<0001> stringwidth exch pop {vertical} add abs .01 gt {{badheight}} if ")
        source.write_text(raw + "\n" + vertical_check + "\n/F /Identity-H [/Instance] composefont 10 scalefont setfont "
                          f"<0001> stringwidth pop {width/100} sub abs .01 gt {{badwidth}} if "
                          "10 10 moveto <0001> show showpage")
        subprocess.run(["java", "-cp", classpath, "io.github.carstenartur.postscript.render.PsPdfCli",
                        source, root / "dynamic.pdf", "40", "40"], check=True, timeout=30)
        drawing = (root / "dynamic.pdf").read_bytes().split(b"stream\n")[1]
        right = 10 + (width-100)/100
        expected = f"10 10 m\n{right:g} 10 l\n{(10+right)/2:g} 17 l\nh\nf".encode()
        if expected not in drawing:
            raise RuntimeError("Runtime contour differs from the reference design")
        if "--raster" in sys.argv:
            from PIL import Image, ImageChops
            images = []
            for name in ("test", "dynamic"):
                path = root / (name + ".png")
                subprocess.run(["gs", "-q", "-dSAFER", "-dBATCH", "-dNOPAUSE", "-sDEVICE=pnggray",
                                "-r720", "-sOutputFile=" + str(path), root / (name + ".pdf")],
                               check=True, timeout=30)
                with Image.open(path) as image:
                    images.append(image.copy())
            difference = ImageChops.difference(*images)
            changed = sum(difference.histogram()[1:])
            if changed > 160:
                raise RuntimeError(f"Unexpected raster difference of {changed} pixels")
            print("Differing pixels at 720 dpi", changed)
        print("PASS static + runtime", args, width)
    if "--browser" in sys.argv:
        subprocess.run(["npm", "run", "test:browser"], cwd="browser", check=True, timeout=90,
                       env={**os.environ, "POSTSCRIPT_TEST_INSTANCE": str(source)})
    for args in [["badx=1"], ["wght=nan"], ["wght=999"], ["wght=600", "wght=400"]]:
        try:
            api["instance"](font, args)
        except ValueError:
            continue
        raise RuntimeError("Unexpected axis acceptance")
