"""Cross-check release notes and optional timing evidence against the staged binaries."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--distribution", type=Path, default=root / "target/distribution")
parser.add_argument("--notes", type=Path, default=root / "target/release-evidence.md")
parser.add_argument("--timings", type=Path)
args = parser.parse_args()
notes = args.notes.read_text(encoding="utf-8")
version = ET.parse(root / "pom.xml").findtext("{*}version")
package = json.loads((root / "browser/package.json").read_text(encoding="utf-8"))
npm = package["name"].lstrip("@").replace("/", "-") + "-" + package["version"] + ".tgz"


def check(label, filename):
    binary = args.distribution / filename
    digest = hashlib.sha256(binary.read_bytes()).hexdigest()
    rows = re.findall(r"^\| " + re.escape(label) + r" \| `([a-f0-9]{64})` \|$", notes, re.MULTILINE)
    if rows != [digest]:
        raise SystemExit(f"Missing, duplicate or stale release digest for {filename}")
    inventory = json.loads(binary.with_suffix(".cdx.json").read_text(encoding="utf-8"))
    hashes = inventory["metadata"]["component"]["hashes"]
    if [h["content"] for h in hashes if h["alg"] == "SHA-256"] != [digest]:
        raise SystemExit(f"Stale SBOM for {filename}")
    print(f"Matched {label} to release notes and SBOM")
    return digest


jar = check("Java JAR", f"java-postscript-{version}.jar")
check("npm tarball", npm)
check("FOP plugin", f"java-postscript-fop-{version}.jar")
check("ImageIO plugin", f"java-postscript-imageio-{version}.jar")
check("FOP standalone", f"java-postscript-fop-{version}-standalone.jar")
check("ImageIO standalone", f"java-postscript-imageio-{version}-standalone.jar")
if args.timings:
    report = json.loads(args.timings.read_text(encoding="utf-8"))
    if report["jar"] != jar:
        raise SystemExit("Timings refer to a different Java JAR")
    print("Matched timing report to Java JAR")
    for fixture in ("gnuplot-lines", "graphviz-graph", "inkscape-shapes", "matplotlib-lines", "dvips-typesetting"):
        rows = re.findall(r"^\| " + fixture + r" \| `([a-f0-9]{64})` \|$", notes, re.MULTILINE)
        if rows != [report.get("fixtures", {}).get(fixture, {}).get("sha256")]:
            raise SystemExit(f"Missing, duplicate or stale EPS digest for {fixture}")
    print("Matched five timing inputs to release evidence")
