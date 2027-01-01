# SPDX-License-Identifier: MIT
"""Cross-check LanguageLevels 1 and 2 independently of registration order.

The usual audit is offline and uses only the Python standard library. With
--pdf, Poppler reads the exact Adobe PLRM third edition described in
conformance/level12.md. No third-party interpreter or network access is used.
"""
import argparse
from collections import Counter, defaultdict
import csv
from hashlib import sha256
from pathlib import Path
import runpy
import subprocess
import sys
from unicodedata import normalize
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[1]
REFERENCE_SHA256 = "6b29e79e4ab64aaa61a3fb27a0f36838c01f2530362873ac316bdb493a1bab6b"
INDEX_SHA256 = "8de8ad4c25d6794207229b09b51e8e3e77c3ba8b5a784205f2cf27b647874fdc"
INDEX = "conformance/level12-bindings.tsv"
CASES = "conformance/level12-behaviors.tsv"
FIELDS = "name level scope summary_pages detail_page appendix_page".split()
EXCEPTIONS = {"internaldict": "optional", "exitserver": "historic", "serverdict": "historic"}
DICTIONARY = {"errordict", "$error", "StandardEncoding", "GlobalFontDirectory",
              "UserObjects", "shareddict", "SharedFontDirectory"}


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def extract(pdf):
    """Use printed page, font and column to distinguish signatures from prose."""
    require(sha256(pdf.read_bytes()).hexdigest() == REFERENCE_SHA256,
            "Expected the reviewed Adobe PLRM third edition PDF")
    xml = subprocess.check_output(["pdftohtml", "-xml", "-i", "-zoom", "1",
                                   "-f", "522", "-l", "749", "-stdout", str(pdf.resolve())])
    pages = ElementTree.fromstring(xml).findall("page")
    sizes = {font.get("id"): int(font.get("size")) for page in pages
             for font in page.findall("fontspec") if font.get("family").endswith("MyriadMM_565_600_")}
    summary = defaultdict(list)
    details, errors, additions, later = {}, set(), {}, set()
    for page in pages:
        number = int(page.get("number")) - 14
        for item in page.findall("text"):
            size = sizes.get(item.get("font"))
            name = normalize("NFKC", "".join(item.itertext()).strip())
            if not name:
                continue
            left, top = int(item.get("left")), int(item.get("top"))
            if 508 <= number <= 523 and size == 9 and left < 267:
                if number == 523 and top >= 200:
                    errors.add(name)
                else:
                    summary[name].append(number)
            elif 524 <= number <= 723 and size == 10 and left < 207:
                require(name not in details, f"Duplicate §8.2 heading {name}")
                details[name] = number
            elif number == 726 and size == 9 and (top < 210 or left > 200):
                # A.1 and table A.1. StartData is one heading with two ProcSet owners.
                later.add(name)
            elif size == 9 and (number == 732 or (number == 733 and top < 365)):
                # Normalize two misprints in A.2 against §§8.1 and 8.2.
                additions[{"setcolortranfer": "setcolortransfer",
                           "UserObject": "UserObjects"}.get(name, name)] = number
    require((len(summary), sum(map(len, summary.values())), len(errors), len(details),
             len(additions), len(later)) == (343, 391, 28, 412, 113, 39),
            "Check PLRM page coordinates and Poppler version")
    require(set(details) == set(summary) | errors | later | set(additions) | set(EXCEPTIONS) | {"eexec"},
            "Unaccounted §8.2 heading")
    result = []
    for name in sorted(set(details) - later):
        scope = EXCEPTIONS.get(name)
        if name in errors:
            scope = "error"
        if scope is None:
            scope = "summary" if name in summary else ("alias" if name in additions else "detail")
        level = ("2" if name in additions else "1") if scope in {"summary", "alias", "detail"} else "-"
        result.append((name, level, scope, "523" if name in errors else ",".join(map(str, summary.get(name, []))) or "-",
                       str(details[name]), str(additions.get(name, "-"))))
    return result


def table(path, fields):
    with path.open(encoding="utf-8", newline="") as stream:
        rows = csv.reader(stream, delimiter="\t")
        require(next(rows, []) == fields, f"Incorrect columns in {path}")
        for row in rows:
            require(len(row) == len(fields) and all(v and v == v.strip() for v in row),
                    f"Malformed row in {path}:{rows.line_num}")
            yield tuple(row)


def baseline(path):
    # Reject page edits even if no operator changed and no PDF is present.
    data = path.read_text(encoding="utf-8").encode("utf-8")
    require(sha256(data).hexdigest() == INDEX_SHA256, "The reviewed PLRM page index changed")
    return list(table(path, FIELDS))


def audit_bindings(reference, registry):
    require(len({row[0] for row in reference}) == len(reference), "Duplicate reference name")
    expected = {}
    repeats = set()
    occurrences = 0
    for name, level, scope, summary, detail, appendix in reference:
        require(detail.isdecimal() and 524 <= int(detail) <= 723, f"Invalid §8.2 page for {name}")
        if scope in {"historic", "optional", "error"}:
            require(scope == EXCEPTIONS.get(name, "error") and level == appendix == "-" and
                    summary == ("523" if scope == "error" else "-"),
                    f"Invalid special case {name}")
            continue
        require(level in {"1", "2"} and ((level == "1" and appendix == "-") or
                (level == "2" and appendix in {"732", "733"})), f"Invalid A.2 page for {name}")
        if scope == "summary":
            pages = summary.split(",")
            require(all(p.isdecimal() and 508 <= int(p) <= 523 for p in pages),
                    f"Invalid §8.1 pages for {name}")
            occurrences += len(pages)
            if len(pages) > 1:
                repeats.add(name)
        else:
            require(summary == "-" and scope == ("detail" if name == "eexec" else "alias"),
                    f"Unexpected §8.1 exclusion {name}")
        expected[name] = (level, scope, "dictionary" if name in DICTIONARY else "registry")
    actual = {name: (level, scope, binding) for name, level, scope, binding in registry if level in {"1", "2"}}
    require(len(actual) == sum(level in {"1", "2"} for _, level, *_ in registry),
            "Duplicate level assignment")
    mismatch = sorted(n for n in actual.keys() | expected.keys() if actual.get(n) != expected.get(n))
    require(not mismatch, f"PLRM binding differences: {mismatch}")
    require((len(reference), len(expected), occurrences, len(repeats)) == (373, 342, 384, 32),
            "Check number of reference entries and repeated signatures")
    return repeats


def audit_cases(cases, repeats, matrix, programs):
    # This map locks the reviewed feature scope and the operand families
    # appearing several times in the summary, including aliases across types.
    expected = {key for key in matrix if key[1] in {"1", "2"} and
                (key[0].startswith("feature.") or key[0].removeprefix("language.") in repeats)}
    seen = set()
    for key, levels, section, examples, focus in cases:
        require(levels in {"1", "2", "12"} and len(focus) > 15, f"Invalid review for {key}")
        for level in levels:
            row = (key, level)
            require(row in expected and row not in seen, f"Extra or duplicate review {row}")
            seen.add(row)
            _, source, _, decision, _, _, tests = matrix[row]
            require(source == section, f"PLRM section changed for {row}")
            if row[0] == "feature.inventory-review":
                require(examples == "-", "A test cannot stand in for the independent review")
                continue
            require(decision in {"verified", "unavailable"}, f"Reassess {row}")
            ids = examples.split(",")
            require(len(set(ids)) == len(ids), f"Repeated example for {row}")
            for name in ids:
                require(name in tests.split(",") and name in programs and level in programs[name][0],
                        f"Example {name} lost its link to {row}")
            require(any(programs[n][1] in {"positive", "graphics"} for n in ids),
                    f"No positive witness for {row}")
    require(expected == seen, f"Missing level reviews: {sorted(expected - seen)}")


def evidence(reference, matrix, programs):
    # Reports tests linked explicitly in reviews.tsv. Counts are per row,
    # never summed across the matrix because one example can support many rows.
    pages = {"language." + name: detail for name, level, _, _, detail, _ in reference if level != "-"}
    for (name, level), row in sorted(matrix.items()):
        if level not in {"1", "2"}:
            continue
        _, section, _, decision, report, _, tests = row
        counts = Counter(programs[t][1] for t in tests.split(",") if t != "-")
        yield (name, level, pages.get(name, section), decision, report, counts["positive"],
               counts["negative"], counts["graphics"], tests)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pdf", type=Path, help="Re-extract the baseline from a local copy with pdftohtml")
    parser.add_argument("--evidence", action="store_true", help="Write the level and test crosswalk as TSV")
    args = parser.parse_args()
    reference = baseline(ROOT / INDEX)
    if args.pdf:
        require(reference == extract(args.pdf), "Reference crosswalk differs from the Adobe PDF")
    registry = list(table(ROOT / "docs/language-levels.tsv", "name level scope binding".split()))
    repeats = audit_bindings(reference, registry)
    project = runpy.run_path(str(ROOT / "scripts/audit-plrm.py"))
    matrix = project["matrix"](project["audit"]())
    cases = table(ROOT / CASES, "id levels section examples focus".split())
    programs = project["shared_tests"]()
    audit_cases(cases, repeats, matrix, programs)
    if args.evidence:
        writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
        writer.writerow("id level page_or_section decision report positive negative graphics tests".split())
        writer.writerows(evidence(reference, matrix, programs))
        return
    for level in "12":
        statuses = Counter(row[3] for (_, tier), row in matrix.items() if tier == level)
        count = sum(1 for name, tier in matrix if tier == level and name.startswith("language."))
        print(f"Level {level}: {count} bindings, {statuses['verified']} verified rows, "
              f"{statuses['unavailable']} unavailable, {statuses['open']} open")
    print(f"{len(repeats)} repeated summary names cross-checked. This is a technical inventory audit.")


if __name__ == "__main__":
    main()
