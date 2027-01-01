"""Join the checked PLRM matrix to core Java source anchors. Standard library only."""
import argparse
from collections import Counter
import csv
from pathlib import Path
import re
import runpy
import sys

ROOT = Path(__file__).resolve().parents[1]
JAVA = Path("src/main/java/io/github/carstenartur/postscript")
# These classes implement application contracts, with no external language semantics.
LOCAL = {
    "DrawingTrace", "ExecutionProfile", "InspectionSession", "ProfileCollector",
    "ProfileHistory", "ResourceUsage",  # profiling, traces and debugger views
    "render/FailureReducer", "render/ReduceCli",  # diagnostic minimizer
    "render/PageRenderer", "render/PostScriptInput", "render/PsPdfCli",  # host wiring
    "render/VectorRgb",  # optional JVM vector arithmetic
}
SUPPLEMENTS = {"chameleon.md", "formats.md"}
# Ignore Java literals including text blocks. Match references inside comments only.
TOKENS = re.compile(r'''(?P<comment>//[^\n]*|/\*[\s\S]*?\*/)|"""(?:\\[\s\S]|(?!""")[^\\])*"""|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*' ''', re.VERBOSE)
SOURCE = re.compile(
    r"\b(?:PLRM\b|PostScript Language Reference|(?:Technical Notes?|TN)\s*#?\s*\d{4}\b|"
    r"Adobe Type 1 Font Format|OpenType \d+\.\d+|T\.(?:4|6|81)\b|RFC \d{3,5}\b|"
    r"EPSF 3\.0|US 5,664,086|PNG 2nd edition|SVG 1\.1|ISO (?:32000-1|19005-2):\d{4})"
)


def anchors(text):
    for token in TOKENS.finditer(text):
        if token.lastgroup == "comment":
            ref = SOURCE.search(token.group())
            if ref:
                yield text.count("\n", 0, token.start() + ref.start()) + 1


def sources(root, required):
    folder = root / "conformance"
    classes = {f.relative_to(root / JAVA).with_suffix("").as_posix(): f
               for f in (root / JAVA).rglob("*.java")}
    mapped = {}
    linked = set()
    for report, values in required:
        if report in mapped or not re.fullmatch(r"[a-z0-9-]+\.md", report):
            raise SystemExit(f"Duplicate or invalid report {report}")
        doc = folder / report
        if not doc.is_file() or not re.search(r"\bPLRM\b|Language Reference", doc.read_text(encoding="utf-8")):
            raise SystemExit(f"Missing language reference in {report}")
        names = values.split(",")
        if len(set(names)) != len(names):
            raise SystemExit(f"Repeated source in {report}")
        for name in names:
            if name in LOCAL or name not in classes:
                raise SystemExit(f"Unknown or host-only source {name} in {report}")
            linked.add(name)
        mapped[report] = names
    unmatched = set(classes) ^ (LOCAL | linked)
    if unmatched:
        raise SystemExit(f"Review source coverage: {sorted(unmatched)}")
    locations = {}
    for name in sorted(linked):
        path = classes[name]
        line = next(anchors(path.read_text(encoding="utf-8")), None)
        if not line:
            raise SystemExit(f"Missing specification comment in {name}")
        locations[name] = f"{path.relative_to(root).as_posix()}#L{line}"
    return mapped, locations


def check_summary(readme, rows):
    counts = Counter((level, fields[3]) for (_, level), fields in rows.items())
    table = []
    for level in ("1", "2", "3"):
        decisions = (counts[level, state] for state in ("verified", "unavailable", "open"))
        table.append("| " + " | ".join([level, *map(str, decisions)]) + " |")
    if "\n".join(table) not in readme:
        raise SystemExit("Update the language-level review totals in README.md")


def validate(root=ROOT):
    audit = runpy.run_path(str(root / "scripts/audit-plrm.py"))
    rows = audit["matrix"](audit["audit"]())
    records = audit["records"](root / "conformance/implementation.tsv", "report classes")
    mapping, locations = sources(root, records)
    check_summary((root / "README.md").read_text(encoding="utf-8"), rows)
    reports = {fields[4] for fields in rows.values() if fields[3] != "open"}
    diff = set(mapping) ^ (reports | SUPPLEMENTS)
    if diff:
        raise SystemExit(f"Unmatched report links: {sorted(diff)}")
    notice = (root / "NOTICE").read_text(encoding="utf-8").strip()
    if not notice.startswith("PostScript language command list: Copyright © 1985–1999 Adobe Systems Incorporated."):
        raise SystemExit("Review the PLRM §1.5 notice")
    if notice not in (root / "browser/THIRD_PARTY_NOTICES.md").read_text(encoding="utf-8"):
        raise SystemExit("Missing browser command list notice")
    if "# " + notice.splitlines()[0] not in (root / "docs/plrm-8.1.txt").read_text(encoding="utf-8").splitlines():
        raise SystemExit("Missing command list notice in the reference index")
    return rows, mapping, locations


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--trace", action="store_true", help="Export TSV evidence for every requirement")
    args = parser.parse_args()
    rows, mapping, locations = validate()
    if args.trace:
        out = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
        out.writerow("id level plrm decision report implementation tests".split())
        for (name, level), (_, section, _, decision, report, _, tests) in sorted(rows.items()):
            paths = [locations[c] for c in mapping.get(report, [])]
            out.writerow((name, level, section, decision, report, ",".join(paths) or "-", tests))
    else:
        status = Counter(row[3] for row in rows.values())
        print(f"{len(rows) - status['open']} reviewed rows, {status['open']} open, "
              f"{len(mapping) - len(SUPPLEMENTS)} review reports, {len(SUPPLEMENTS)} supplements, "
              f"{len(locations)} cited files, {len(LOCAL)} project helpers")


if __name__ == "__main__":
    main()
