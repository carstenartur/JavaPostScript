"""Audit JavaPostScript's name inventory against the Adobe PLRM, third edition.

https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf (printed page numbers).
The scope 'summary' joins §8.1 (pp. 508–523) to A.1 (p. 726) and A.2
(pp. 732–733). Level 1 is the remainder. For the A.2 entries setcolortranfer
and UserObject, use the §8.1 spellings setcolortransfer and UserObjects.
Level means the base level of a name. Operand variants can require a later level.

'alias' covers five additional A.2 names. 'detail' covers eexec (§8.2, p. 576).
Other registry names have no level assigned by this audit. Table A.1 counts
(ProcSet, name) pairs. The two StartData entries have different owners.
Bindings are reviewed inventory data. ConformanceInventoryTest checks the
registry and §8.1 lookup at runtime. Neither audit verifies full semantics.
"""
import argparse
from collections import Counter
import csv
from pathlib import Path
import sys
import re

DOCS = Path(__file__).resolve().parents[1] / "docs"
DICTIONARIES = {"errordict", "$error", "StandardEncoding", "GlobalFontDirectory",
                "UserObjects", "shareddict", "SharedFontDirectory"}
PROCSETS = {"BitmapFontInit": 3, "CIDInit": 23, "ColorRendering": 3,
            "FontSetInit": 1, "Trapping": 3}


def records(filename, header):
    with (DOCS / filename).open(encoding="utf-8", newline="") as source:
        rows = csv.reader(source, delimiter="\t")
        columns = header.split()
        if next(rows, []) != columns:
            raise SystemExit(f"{filename}: unexpected columns")
        for row in rows:
            if len(row) != len(columns) or any(not v or v != v.strip() for v in row):
                raise SystemExit(f"{filename}:{rows.line_num}: invalid fields")
            yield row


def check_set(label, actual, expected):
    if actual != expected:
        raise SystemExit(f"{label}: missing {sorted(expected - actual)}, unexpected {sorted(actual - expected)}")


def audit():
    names = [name for line in (DOCS / "plrm-8.1.txt").read_text(encoding="utf-8").splitlines()
             if not line.startswith("#") for name in line.split()]
    if len(set(names)) != 343 or len(names) != 343:
        raise SystemExit("Check the source transcription for omissions or duplicates")
    inventory = {}
    for name, status in records("conformance.tsv", "operator status"):
        if name in inventory or status not in {"partial", "implemented-unverified", "verified", "missing"}:
            raise SystemExit(f"Duplicate or invalid conformance entry: {name}")
        inventory[name] = status

    rows = {}
    scopes = {"summary": {"1", "2", "3"}, "detail": {"1"}, "alias": {"2"}, "other": {"-"}}
    scopes.update({"ProcSet." + key: {"3"} for key in PROCSETS})
    for name, level, scope, binding in records("language-levels.tsv", "name level scope binding"):
        if (scope, name) in rows or level not in scopes.get(scope, ()):
            raise SystemExit(f"Duplicate or invalid level assignment: {scope} {name} {level}")
        if binding == "gap" and scope.startswith("ProcSet."):
            status = "gap"
        elif binding == "procedure" and scope in {"ProcSet.ColorRendering", "ProcSet.FontSetInit"}:
            status = "procedure"
        elif binding == "dictionary" and name in DICTIONARIES:
            status = "dictionary"
        elif binding == "registry" and inventory.get(name, "missing") != "missing":
            status = inventory[name]
        else:
            raise SystemExit(f"Invalid binding: {scope} {name} {binding}")
        rows[scope, name] = (level, status)

    check_set("Summary", {n for s, n in rows if s == "summary"}, set(names))
    check_set("Aliases", {n for s, n in rows if s == "alias"},
              {"currentshared", "setshared", "scheck", "shareddict", "SharedFontDirectory"})
    check_set("Operator details", {n for s, n in rows if s == "detail"}, {"eexec"})
    check_set("Dictionary", {n for (_, n), (_, st) in rows.items() if st == "dictionary"}, DICTIONARIES)
    check_set("Registry", {n for (_, n), (_, st) in rows.items() if st not in {"gap", "dictionary", "procedure"}},
              {n for n, st in inventory.items() if st != "missing"})
    repeated = {n for n, count in Counter(n for _, n in rows).items() if count > 1}
    check_set("Repeated bindings", repeated, {"StartData"})
    check_set("StartData owners", {s for s, n in rows if n == "StartData"},
              {"ProcSet.CIDInit", "ProcSet.FontSetInit"})
    levels = Counter(level for (scope, _), (level, _) in rows.items() if scope == "summary")
    if levels != {"1": 228, "2": 108, "3": 7}:
        raise SystemExit(f"Review §8.1 assignments against Appendix A: {levels}")
    for owner, count in PROCSETS.items():
        if sum(scope == "ProcSet." + owner for scope, _ in rows) != count:
            raise SystemExit(f"Check Table A.1 entries for {owner}")
    return rows


def shared_tests():
    folder = DOCS.parent / "src/browser/test"
    tests = {}
    for stem, column in (("programs", "kind"), ("graphics", "samples")):
        for name, levels, value, _ in records(folder / (stem + ".tsv"), f"id levels {column} program"):
            if name in tests:
                raise SystemExit(f"Duplicate shared test {name}")
            kind = value if stem == "programs" else "graphics"
            if kind not in {"positive", "negative", "graphics"} or levels not in {
                    "1", "2", "3", "1,2", "1,3", "2,3", "1,2,3"}:
                raise SystemExit(f"Invalid shared test {name}")
            tests[name] = (levels.split(","), kind)
    return tests


def check_evidence(key, decision, references, tests):
    ids = [] if references == "-" else references.split(",")
    if len(set(ids)) != len(ids):
        raise SystemExit(f"Repeated evidence for {key}")
    for name in ids:
        if name not in tests or key[1] not in tests[name][0]:
            raise SystemExit(f"Unknown or inapplicable test {name} for {key}")
    if decision == "verified" and not any(tests[name][1] in {"positive", "graphics"} for name in ids):
        raise SystemExit(f"Missing positive evidence for {key}")


def matrix(rows):
    # Stable IDs preserve ownership when two ProcSets export the same name.
    result = {}
    for (scope, name), (minimum, binding) in rows.items():
        if minimum == "-":
            continue
        owner = scope if scope.startswith("ProcSet.") else "language"
        for level in range(int(minimum), 4):
            key = (owner + "." + name, str(level))
            if key in result:
                raise SystemExit(f"Duplicate requirement {key}")
            result[key] = ["required", "8.2", binding, "open", "-", "All operand forms, results, side effects and errors"]
    features = set()
    for name, levels, kind, section, criterion in records(DOCS.parent / "conformance/features.tsv",
                                                         "id levels kind plrm criterion"):
        if (not re.fullmatch(r"[a-z][a-z0-9-]*", name) or name in features
                or kind not in {"required", "optional", "device"}
                or levels not in {"1", "2", "3", "12", "23", "123"}):
            raise SystemExit(f"Invalid feature {name}")
        features.add(name)
        for level in levels:
            result["feature." + name, level] = [kind, section, "-", "open", "-", criterion]
    if len(features) < 66 or "inventory-review" not in features:
        raise SystemExit("Check feature inventory for omissions")
    folder = DOCS.parent / "conformance"
    tests = shared_tests()
    for fields in result.values():
        fields.append("-")
    for name, level, decision, report, evidence in records(folder / "reviews.tsv", "id level decision report tests"):
        key = (name, level)
        if key not in result or result[key][3] != "open":
            raise SystemExit(f"Unknown or repeated review {key}")
        kind, _, binding, *_ = result[key]
        if decision != "verified" and not (decision == "unavailable" and kind in {"optional", "device"}):
            raise SystemExit(f"Invalid decision for {key}")
        if binding not in {"-", "verified", "dictionary", "procedure"}:
            raise SystemExit(f"Unverified binding {key}")
        path = (folder / report).resolve()
        if (not path.is_relative_to(folder.resolve()) or path.suffix != ".md" or not path.is_file()
                or not path.read_text(encoding="utf-8").strip()):
            raise SystemExit(f"Missing review report {report}")
        check_evidence(key, decision, evidence, tests)
        result[key][3:5] = [decision, report]
        result[key][-1] = evidence
    for key, fields in result.items():
        if fields[2] == "verified" and fields[3] == "open":
            raise SystemExit(f"Missing level review for verified binding {key}")
    return result


def require_ready(result):
    pending = Counter(level for (_, level), row in result.items() if row[3] == "open")
    if pending:
        raise SystemExit(f"1.0 conformance review incomplete. Open rows per level: {dict(sorted(pending.items()))}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--matrix", action="store_true", help="Export per-level requirements and review state")
    mode.add_argument("--require-1-0", action="store_true", help="Reject outstanding conformance requirements")
    mode.add_argument("--tsv", action="store_true", help="Join the level table to the current implementation status")
    args = parser.parse_args()
    rows = audit()
    requirements = matrix(rows)
    if args.require_1_0:
        require_ready(requirements)
        return
    if args.matrix:
        writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
        writer.writerow("id level kind plrm binding decision report criterion tests".split())
        for key, fields in sorted(requirements.items()):
            writer.writerow([*key, *fields])
        return
    if args.tsv:
        writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
        writer.writerow(["name", "level", "scope", "status"])
        for (scope, name), (level, status) in rows.items():
            writer.writerow([name, level, scope, status])
        return
    print("Matrix requirements across levels:", len(requirements))
    for level in ("1", "2", "3"):
        decisions = Counter(row[3] for (_, lev), row in requirements.items() if lev == level)
        print(f"Level {level} reviews: {decisions['verified']} verified, "
              f"{decisions['unavailable']} unavailable, {decisions['open']} open")
    summary = [st for (s, _), (_, st) in rows.items() if s == "summary"]
    registered = len(summary) - summary.count("dictionary")
    print(f"PLRM summary: {len(summary)} distinct names, {registered} registered")
    print("§8.1 name counts by base level (no semantic coverage claim)")
    for level in ("1", "2", "3"):
        counts = Counter(st for (scope, _), (lev, st) in rows.items() if scope == "summary" and lev == level)
        detail = ", ".join(f"{n} {status}" for status, n in sorted(counts.items()))
        print(f"Level {level}: {sum(counts.values())} names ({detail})")
    print("Outside §8.1: five A.2 aliases and eexec (§8.2).")
    print("No level assigned:", *sorted(n for s, n in rows if s == "other"))
    for owner, count in PROCSETS.items():
        gaps = [n for (s, n), (_, st) in rows.items() if s == "ProcSet." + owner and st == "gap"]
        print(f"Table A.1 {owner}: {count - len(gaps)}/{count} tracked bindings. Gaps:", *gaps)


if __name__ == "__main__":
    main()
