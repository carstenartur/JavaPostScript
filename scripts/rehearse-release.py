"""Rebuild the Git index twice, compare unsigned packages and test the staged products."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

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
fixtures = ("gnuplot-lines", "graphviz-graph", "inkscape-shapes", "matplotlib-lines", "dvips-typesetting")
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


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def build(folder, validate):
    folder.mkdir()
    run(root, "git", "checkout-index", "--all", "--prefix=" + folder.as_posix() + "/")
    run(folder, "git", "init", "-q")
    run(folder, "git", "add", "-f", ".")
    if validate:
        run(folder, *maven, "-Pquality", "verify", "pmd:cpd-check")
        tests = "IndexedNamesIT,NumericDifferentialIT,ErrorDifferentialIT,DecoderDifferentialIT,PdfDifferentialIT,ExtendedDifferentialIT"
        flags = []
        if args.cmyk:
            flags.append("-Dpostscript.testCmykProfile=" + str(args.cmyk.resolve(strict=True)))
        if args.corpus:
            corpus = folder / "target/corpus"
            corpus.mkdir(exist_ok=True)
            for name in fixtures:
                shutil.copyfile(args.corpus / (name + ".eps"), corpus / (name + ".eps"))
            tests += ",GhostscriptIT"
            flags.extend(["-Dcorpus.strict=true", "-Dcorpus.inkscape.required=true", "-Dcorpus.dvips.required=true"])
            run(folder, *maven, *flags, "-Dtest=CorpusIT", "test")
        run(folder, *maven, "-Pghostscript", "-Dit.test=" + tests, *flags, "verify")
        run(folder, sys.executable, "scripts/audit-plrm.py")
    else:
        run(folder, *maven, "-DskipTests", "package")
    run(folder, *maven, "-DskipTests", "install")
    run(folder, "bash", "scripts/build-plugins.sh")
    run(folder, *maven, "-Pbrowser", "-DskipTests", "package")
    run(folder / "browser", "npm", "run", "copy")
    run(folder / "browser", "npm", "pack", "--json")
    run(folder, sys.executable, "scripts/prepare-distribution.py")


def quality_summary(build):
    lines = ["## Local checks", "", "| Suite | Tests | Skipped |", "| --- | ---: | ---: |"]
    for directory, label in (("surefire-reports", "Unit and corpus"), ("failsafe-reports", "Integration")):
        suites = [ET.parse(report).getroot() for report in (build / directory).glob("TEST-*.xml")]
        total = sum(int(suite.attrib["tests"]) for suite in suites)
        skipped = sum(int(suite.attrib["skipped"]) for suite in suites)
        if total <= skipped or any(int(suite.attrib[key]) for suite in suites for key in ("errors", "failures")):
            raise SystemExit(f"Missing successful {label} results or failing tests")
        lines.append(f"| {label} | {total} | {skipped} |")
    lines.extend(["", "Coverage from the quality build", ""])
    coverage = ET.parse(build / "site/jacoco/jacoco.xml").getroot()
    for kind in ("LINE", "BRANCH"):
        counter = coverage.find(f"counter[@type='{kind}']")
        covered = int(counter.attrib["covered"])
        total = covered + int(counter.attrib["missed"])
        lines.append(f"- {kind.title()} coverage {covered}/{total} ({covered/total:.1%})")
    groups = ET.parse(build / "cpd.xml").findall("{*}duplication")
    lines.append(f"- CPD duplicate groups {len(groups)}")
    lines.append("- Offline Java, JavaScript and Wasm consumers produced identical SVG output.")
    return lines


def write_evidence(folder, tree):
    distribution = folder / "target/distribution"
    pom, = distribution.glob("*.pom")
    jar = pom.with_suffix(".jar")
    package, = distribution.glob("*.tgz")
    lines = ["# Unsigned release rehearsal", "", f"Source tree `{tree}`", "",
             "| Product | SHA-256 |", "| --- | --- |"]
    version = pom.stem.removeprefix("java-postscript-")
    for label, path in (("Java JAR", jar), ("npm tarball", package),
                        ("FOP plugin", distribution / f"java-postscript-fop-{version}.jar"),
                        ("ImageIO plugin", distribution / f"java-postscript-imageio-{version}.jar"),
                        ("FOP standalone", distribution / f"java-postscript-fop-{version}-standalone.jar"),
                        ("ImageIO standalone", distribution / f"java-postscript-imageio-{version}-standalone.jar")):
        lines.append(f"| {label} | `{digest(path)}` |")
    lines.extend(["", "Two independent builds compared. Browser and PDF/A checks passed.",
                  "Strict EPS corpus " + ("passed." if args.corpus else "not requested."),
                  "CMYK table " + ("tested." if args.rgb else "not requested."), "",
                  *quality_summary(folder / "target"), "", "## Build environment", ""])
    for command in (["java", "-version"], ["mvn", "-version"], ["node", "--version"],
                    ["npm", "--version"], ["gs", "--version"], [sys.executable, "--version"]):
        result = subprocess.run(command, env=env, capture_output=True, text=True, check=True)
        version = (result.stdout or result.stderr).splitlines()[0]
        lines.append(f"- {Path(command[0]).name} `{version}`")
    lines.extend(["", "## Reference inputs", "", "| Input | SHA-256 |", "| --- | --- |"])
    for label, path in inputs.items():
        lines.append(f"| {label} | `{initial[label]}` |")
        if digest(path) != initial[label]:
            raise SystemExit(f"Reference input changed during rehearsal: {label}")
    notes = folder / "target/rehearsal.md"
    notes.write_text("\n".join(lines) + "\n", encoding="utf-8")
    run(folder, sys.executable, "scripts/check-release-evidence.py", "--notes", notes)
    return notes


run(root, "git", "diff", "--quiet", "--")
inputs = {"sRGB profile": profile}
if args.cmyk:
    inputs["CMYK profile"] = args.cmyk
if args.rgb:
    inputs["RGB profile"] = args.rgb
if args.corpus:
    for key in ("POSTSCRIPT_SANS", "POSTSCRIPT_SERIF"):
        if not env.get(key) or not Path(env[key]).is_file():
            parser.error(f"--corpus requires {key} pointing to a local font file")
        inputs[key] = Path(env[key]).resolve()
        env[key] = str(inputs[key])
    for name in fixtures:
        inputs[name] = args.corpus / (name + ".eps")
initial = {label: digest(path) for label, path in inputs.items()}
# Check the actual launcher, including system wrappers, before both Maven builds.
run(root / "browser", "node", "-e", """
require('playwright').chromium.launch({
  executablePath: process.env.CHROMIUM_EXECUTABLE || undefined,
  headless: true, args: ['--no-sandbox', '--disable-gpu']
}).then(async browser => {
  console.log('Chromium preflight', browser.version());
  await browser.close();
}).catch(error => { console.error(error); process.exitCode = 1; });
""")
run(root, "verapdf", "--version")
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
    run(primary, sys.executable, "scripts/smoke-consumers.py")
    notes = write_evidence(primary, tree)
    if snapshot() != tree or destination.exists():
        raise SystemExit("Source index or output directory changed during release checks")
    (primary / "target/distribution").rename(destination)
    notes.replace(target / "rehearsal.md")
print("Verified unsigned distribution", destination, "from", tree)
