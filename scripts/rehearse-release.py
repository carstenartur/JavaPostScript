"""Rebuild the Git index twice, compare unsigned packages and test the staged products."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--srgb", type=Path, required=True)
parser.add_argument("--offline", action="store_true", help="use cached Maven and npm inputs")
parser.add_argument("--corpus", type=Path, help="directory of five previously generated local EPS fixtures")
parser.add_argument("--cmyk", type=Path, help="Ghostscript CMYK reference profile")
parser.add_argument("--rgb", type=Path, help="sample --cmyk to the Ghostscript RGB output profile")
args = parser.parse_args()
if args.rgb and not args.cmyk:
    parser.error("--rgb needs --cmyk")
profile = args.srgb.resolve(strict=True)
target = root / "target"
destination = target / "distribution"
if destination.exists():
    raise SystemExit("Move the existing distribution aside before starting a new rehearsal")
target.mkdir(exist_ok=True)
env = dict(os.environ, NODE_PATH=str(root / "browser/node_modules"))
for key in ("POSTSCRIPT_TEST_PACKAGE", "POSTSCRIPT_TEST_INSTANCE", "POSTSCRIPT_CMYK_TABLE", "POSTSCRIPT_GS_REFERENCE", "POSTSCRIPT_EPS_CORPUS"):
    env.pop(key, None)
maven = ["mvn", "-B", "-ntp"]
if args.offline:
    maven.append("-o")
    env["npm_config_offline"] = "true"


def run(folder, *command):
    subprocess.run(command, cwd=folder, env=env, check=True)


def snapshot():
    return subprocess.check_output(["git", "write-tree"], cwd=root, text=True).strip()


def build(folder, validate):
    folder.mkdir()
    run(root, "git", "checkout-index", "--all", "--prefix=" + folder.as_posix() + "/")
    run(folder, "git", "init", "-q")
    run(folder, "git", "add", "-f", ".")
    if validate:
        run(folder, *maven, "-Pquality", "verify")
        tests = "IndexedNamesIT,NumericDifferentialIT,ErrorDifferentialIT,DecoderDifferentialIT,PdfDifferentialIT,ExtendedDifferentialIT"
        flags = []
        if args.cmyk:
            flags.append("-Dpostscript.testCmykProfile=" + str(args.cmyk.resolve(strict=True)))
        if args.corpus:
            corpus = folder / "target/corpus"
            corpus.mkdir(exist_ok=True)
            for name in ("gnuplot-lines", "graphviz-graph", "inkscape-shapes", "matplotlib-lines", "dvips-typesetting"):
                shutil.copyfile(args.corpus / (name + ".eps"), corpus / (name + ".eps"))
            tests += ",GhostscriptIT"
            flags.extend(["-Dcorpus.strict=true", "-Dcorpus.inkscape.required=true", "-Dcorpus.dvips.required=true"])
            run(folder, *maven, *flags, "-Dtest=CorpusIT", "test")
        run(folder, *maven, "-Pghostscript", "-Dit.test=" + tests, *flags, "verify")
        run(folder, sys.executable, "scripts/audit-plrm.py")
    else:
        run(folder, *maven, "-DskipTests", "package")
    run(folder, *maven, "-Pbrowser", "-DskipTests", "package")
    run(folder / "browser", "npm", "run", "copy")
    run(folder / "browser", "npm", "pack", "--json")
    run(folder, sys.executable, "scripts/prepare-distribution.py")


run(root, "git", "diff", "--quiet", "--")
tree = snapshot()
print("Rehearsing Git tree", tree, flush=True)
with tempfile.TemporaryDirectory(dir=target) as tmp:
    primary, repeat = Path(tmp) / "primary", Path(tmp) / "repeat"
    build(primary, True)
    build(repeat, False)
    run(primary, sys.executable, "scripts/verify-instance.py", "--raster", "--browser")
    run(primary, sys.executable, "scripts/verify-cff2.py", "--browser")
    if args.rgb:
        table = Path(tmp) / "display.rgb"
        run(primary, sys.executable, "scripts/sample-cmyk.py", args.cmyk.resolve(strict=True),
            args.rgb.resolve(strict=True), table)
        env["POSTSCRIPT_CMYK_TABLE"] = str(table)
    if args.corpus:
        env["POSTSCRIPT_EPS_CORPUS"] = "1"
    run(primary, sys.executable, "scripts/verify-distribution.py", "--browser", "--srgb", profile,
        "--compare-with", repeat / "target/distribution")
    if snapshot() != tree or destination.exists():
        raise SystemExit("Source index or output directory changed during release checks")
    (primary / "target/distribution").rename(destination)
print("Verified unsigned distribution", destination, "from", tree)
