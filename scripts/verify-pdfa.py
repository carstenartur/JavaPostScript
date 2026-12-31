"""Generate and independently validate JVM archive output after mvn compile."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--srgb", required=True, type=Path)
parser.add_argument("--verapdf", default="verapdf")
parser.add_argument("--classpath", help="Resolved Java class path, including Document Core")
args = parser.parse_args()
profile = args.srgb.resolve(strict=True)
classpath = args.classpath or os.pathsep.join(("target/classes", Path("target/core.cp").read_text().strip()))
flags = ["-Dpostscript.pdf=2b", f"-Dpostscript.srgbProfile={profile}"]


def export(source, output, options=flags, reject=False):
    eps = source.suffix == ".eps"
    cli = "io.github.carstenartur.postscript.render." + ("EpsPdfCli" if eps else "PsPdfCli")
    command = ["java", *options, "-cp", classpath, cli, source, output]
    if not eps:
        command.extend(["120", "60"])
    result = subprocess.run(command, timeout=60, capture_output=True)
    if reject:
        if result.returncode == 0 or b"IllegalArgumentException" not in result.stderr:
            raise RuntimeError(f"Expected rejection of {source.name}: {result.stderr!r}")
    else:
        result.check_returncode()


def validate(pdf, expected):
    result = subprocess.run([args.verapdf, "--format", "text", "--flavour", "2b", pdf],
                            timeout=120, capture_output=True, text=True)
    lines = result.stdout.strip().splitlines()
    if (len(lines) != 1 or lines[0] != f"{expected} {pdf} 2b"
            or (expected == "PASS" and result.returncode)):
        raise RuntimeError(result.stdout + result.stderr)
    print(expected, pdf.name, "2b")


with tempfile.TemporaryDirectory() as tmp:
    root = Path(tmp)
    cases = {
        "pages": "0 .4 .8 setrgbcolor 5 5 90 40 rectfill showpage\n"
                 "10 10 moveto /Helvetica findfont 12 scalefont setfont (Hello) show showpage",
        "duplex": "<< /PageSize [120 60] /Duplex true /Tumble true >> setpagedevice "
                  "0 0 20 20 rectfill showpage 20 20 20 20 rectfill showpage",
        "keymask": "40 40 scale << /ImageType 4 /Width 2 /Height 1 /BitsPerComponent 8 "
                   "/Decode [1 0] /MaskColor [0 40] /ImageMatrix [2 0 0 -1 0 1] /DataSource <20ff> >> image showpage",
        "stencil": "40 40 scale << /ImageType 3 /InterleaveType 3 "
                   "/DataDict << /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 8 "
                   "/ImageMatrix [2 0 0 -1 0 1] /Decode [0 1] /DataSource <0040> >> "
                   "/MaskDict << /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 1 "
                   "/ImageMatrix [2 0 0 -1 0 1] /Decode [0 1] /DataSource <40> >> >> image showpage",
        "mask": "40 40 scale 1 0 0 setrgbcolor 2 2 true [2 0 0 -2 0 2] <8040> imagemask showpage",
        "vertical": (Path(__file__).resolve().parents[1] / "browser/vertical-fixture.ps").read_text() + " 10 40 moveto <00010001> show showpage",
        "gradient": "<< /ShadingType 2 /ColorSpace /DeviceRGB /Coords [0 0 120 0] "
                    "/Function << /FunctionType 2 /Domain [0 1] /C0 [1 0 0] /C1 [0 0 1] /N 1 >> >> shfill showpage",
    }
    cases["mask-fine"] = (cases["stencil"]
                          .replace("Width 2 /Height 1 /BitsPerComponent 1", "Width 4 /Height 1 /BitsPerComponent 1")
                          .replace("[2 0 0 -1 0 1] /Decode [0 1] /DataSource <40>", "[4 0 0 -1 0 1] /Decode [0 1] /DataSource <50>"))
    cases["legacy-copies"] = "<< /NumCopies null >> setpagedevice /#copies 2 def 5 5 12 12 rectfill showpage"
    cases["cmyk-image"] = "40 40 scale 2 1 8 [2 0 0 -1 0 1] <ff000000000000ff> false 4 colorimage showpage"
    cases["mask-rows-fine"] = (cases["mask-fine"].replace("InterleaveType 3", "InterleaveType 2")
                               .replace(" /DataSource <50>", "").replace("<0040>", "<500040>"))
    cases["accent"] = (Path(__file__).resolve().parents[1] / "browser/seac-fixture.ps").read_text() + " showpage"
    cases["cmyk-stencil"] = "0 0 0 1 setcmykcolor 40 40 scale 2 2 true [2 0 0 -2 0 2] <8040> imagemask showpage"
    cases["mask-rows-coarse"] = (cases["stencil"].replace("InterleaveType 3", "InterleaveType 2")
                                 .replace("Height 1 /BitsPerComponent 8", "Height 2 /BitsPerComponent 8")
                                 .replace("[2 0 0 -1 0 1]", "[2 0 0 -2 0 2]", 1)
                                 .replace(" /DataSource <40>", "").replace("<0040>", "<4000408040>"))
    cases["offset"] = "<< /PageOffset [3 4] >> setpagedevice 1 7 10 5 rectfill showpage"
    cases["mutation"] = "/p { /p load 7 9 put 2 3 4 5 rectfill } def p showpage"
    cases["mask-interpolate"] = cases["stencil"].replace("/MaskDict <<", "/MaskDict << /Interpolate true")
    cases["color-interpolate"] = cases["stencil"].replace("/DataDict <<", "/DataDict << /Interpolate true")
    cases["vertical-segments"] = cases["vertical"].replace("/CIDMap <0001> /GDBytes 1", "/CIDMap [<000000> <01>] /GDBytes 2")
    cases["restore-mode"] = "save true setpacking 3 setobjectformat restore currentpacking not {1 2 7 9 rectfill} if showpage"
    shared = cases["stencil"].replace(" /DataSource <40>", "")
    cases["mask-rows"] = shared.replace("InterleaveType 3", "InterleaveType 2").replace("<0040>", "<400040>")
    cases["mask-pixels"] = (shared.replace("InterleaveType 3", "InterleaveType 1")
                            .replace("Component 1", "Component 8").replace("<0040>", "<00000140>"))
    cases["name-length"] = "/ABCDE length /abc cvx length add 2 3 4 rectfill showpage"
    cases["user-restore"] = "save 123456 setvmthreshold restore currentuserparams /VMThreshold get 8000000 eq {1 2 7 9 rectfill} if showpage"
    cases["odd-hex"] = "(ABC) /ReusableStreamDecode filter 2 string readhexstring not exch length 1 eq and {2 3 4 5 rectfill} if showpage"
    cases["radix"] = "16#A (2#11 rest) cvi 8#6 36#B rectfill showpage"
    cases["globalProc"] = "save true setglobal { 2 3 6 8 rectfill } false setglobal exch restore dup gcheck {exec} {pop} ifelse showpage"
    cases["gray16"] = "20 20 scale 4 1 16 [4 0 0 -1 0 1] <00005555aaaaffff> image showpage"
    cases["color16"] = "20 20 scale 2 1 16 [2 0 0 -1 0 1] <ffff000000000000ffff0000> false 3 colorimage showpage"
    cases["patternComponents"] = "/p << /PatternType 1 /PaintType 2 /TilingType 1 /BBox [0 0 4 4] /XStep 4 /YStep 4 /PaintProc {pop 0 0 2 4 rectfill} >> matrix makepattern def [/Pattern /DeviceRGB] setcolorspace 0 1 0 p setcolor currentcolor pop pop 1 eq exch 0 eq and {0 0 12 8 rectfill} if showpage"
    cases["hexDefinition"] = "currentfile eexec d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9\nx 42 eq {2 3 4 5 rectfill} if showpage"
    cases["stringDefinition"] = "<d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9> eexec x 42 eq {2 3 4 5 rectfill} if showpage"
    cases["cvnInterval"] = "(1add) cvx 1 3 getinterval cvn xcheck {2 3 4 5 rectfill} if showpage"
    cases["native12"] = "20 20 scale 2 1 12 [2 0 0 -1 0 1] <fff000555000fffaaa> false 3 colorimage showpage"
    cases["planar12"] = "20 20 scale 2 1 12 [2 0 0 -1 0 1] <fff000> <000fff> <555aaa> true 3 colorimage showpage"
    cases["vmAlias"] = "/a (hello) def save (ABCD) /ReusableStreamDecode filter a 1 4 getinterval readstring pop pop restore a (hABCD) eq {2 3 4 5 rectfill} if showpage"
    cases["copies"] = "<< /NumCopies 2 >> setpagedevice 1 1 2 2 rectfill copypage 2 2 3 3 rectfill showpage"
    for name, program in cases.items():
        source = root / (name + ".ps")
        source.write_text(program, encoding="ascii")
        pdf = source.with_suffix(".pdf")
        export(source, pdf)
        validate(pdf, "PASS")
    pdf = root / "raster.pdf"
    export(Path(__file__).resolve().parents[1] / "corpus/raster-operators.eps", pdf)
    validate(pdf, "PASS")
    source = root / "pages.ps"
    pdf = root / "ordinary.pdf"
    export(source, pdf, [])
    validate(pdf, "FAIL")
    before = pdf.read_bytes()
    export(source, pdf, flags[:1], reject=True)
    source.write_text("showpage << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> >> "
                      "sethalftone 0 0 5 5 rectfill showpage")
    export(source, pdf, reject=True)
    if before != pdf.read_bytes() or list(root.glob(".archive-*")):
        raise RuntimeError("Failed export modified the destination or left temporary files")
    print("Both rejected exports preserved the existing file")
