#!/usr/bin/env python3
"""Compare live inventories and operator behaviour with local Ghostscript."""
# SPDX-License-Identifier: MIT
import argparse
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
import csv
import re
import os
from pathlib import Path
import subprocess
import sys

from ghostscript_cases import reference

root = Path(__file__).resolve().parents[1]
build = root / os.environ.get("PROBE_BUILD", "target")
classpath = os.pathsep.join([str(build / "classes"), (build / "core.cp").read_text().strip()])
java = ["java", "-XX:-UsePerfData", "-Xmx384m", "-cp", classpath, "scripts/ProbeResources.java"]
gs = ["gs", "-q", "-dSAFER", "-dNODISPLAY", "-dBATCH", "-dNOPAUSE", "-"]


def run(cmd, source):
    return subprocess.run(cmd, input=source, cwd=root, check=True, stdout=subprocess.PIPE,
                          text=True, timeout=120).stdout.splitlines()


def inventory(cmd):
    rows = run(cmd, (root / "scripts/resource-inventory.ps").read_text())
    operators, resources = {}, {}
    for line in rows:
        kind, group, name = line.split(" ", 2)
        if kind == "System":
            operators[name] = group
        elif kind == "ProcSet":
            operators.setdefault(name, "ProcSet/" + group)
        elif kind == "Resource":
            resources.setdefault(group, set()).add(name)
        else:
            raise ValueError(line)
    return operators, resources


# These systemdict values are data, so evaluating them has no opcode dispatch.
BINDINGS = set("FontDirectory ISOLatin1Encoding false globaldict languagelevel null product "
               "revision statusdict systemdict true userdict version".split())


def rows(path):
    with (root / path).open(encoding="utf-8") as source:
        yield from csv.DictReader(source, delimiter="\t")


def cases():
    programs = {}
    links = defaultdict(set)
    for row in rows("src/browser/test/programs.tsv"):
        if "3" in row["levels"].split(","):
            key = row["id"]
            programs[key] = ("files" if key.startswith("fileops.") else "3", row["program"])
    for row in rows("conformance/reviews.tsv"):
        if row["level"] == "3" and row["id"].startswith(("language.", "ProcSet.")):
            links[row["id"].split(".")[-1]].update(row["tests"].split(","))
    for row in rows("conformance/operator-probes.tsv"):
        key = row["id"]
        if key in programs:
            raise ValueError(f"duplicate probe {key}")
        programs[key] = row["profile"], row["program"]
        links[row["operator"]].add(key)
    return programs, links


def measure(programs):
    # Use the existing streaming dispatch counters. A name in a comment, dead branch
    # or error dictionary does not establish that the operator actually ran.
    source = "".join(f"{key}\t{profile}\t{ps}\n" for key, (profile, ps) in programs.items())
    job = subprocess.run([java[0], "-Dpostscript.operatorCounts=true", *java[1:], "cases"],
                         input=source, cwd=root, check=True, capture_output=True, text=True, timeout=180)
    results = dict(zip(programs, job.stdout.splitlines(), strict=True))
    code = (root / "src/main/java/io/github/carstenartur/postscript/Interpreter.java").read_text()
    enum = code.split("enum Opcode {", 1)[1].split('UNKNOWN("")', 1)[0]
    ops = dict(re.findall(r'\b([A-Z][A-Z_0-9]*)\("([^"]+)"\)', enum))
    observed = defaultdict(set)
    sequence = []
    for line in job.stderr.splitlines():
        fields = line.split("\t")
        if fields[0] == "case":
            sequence.append(fields[1])
        elif fields[0] == "postscript.operator" and int(fields[2]) > 0:
            observed[ops[fields[1]]].add(sequence[-1])
    if sequence != list(programs):
        raise ValueError("Missing or misordered case identifiers")
    return results, observed


def coverage(names, programs, links, observed):
    evidence = {}
    for name in sorted(names):
        if name in BINDINGS:
            # Reviewed value/type/identity predicates for non-operator objects.
            candidates = programs.keys()
        else:
            candidates = observed[name]
        evidence[name] = sorted(links[name] & candidates)
    missing = [k for k, ids in evidence.items() if not ids]
    if missing:
        raise ValueError(f"No behavioural evidence for {missing}")
    return evidence


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-only", action="store_true", help="check dispatch coverage without Ghostscript")
    parser.add_argument("--jobs", type=int, default=2, help="parallel Ghostscript processes")
    args = parser.parse_args()
    programs, links = cases()
    names = {r["operator"] for r in rows("docs/conformance.tsv") if r["status"] != "missing"}
    actual, observed = measure(programs)
    evidence = coverage(names, programs, links, observed)
    report = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    report.writerow(["group", "key", "Ghostscript", "JavaPostScript"])
    expected = dict.fromkeys(programs, "-")
    if not args.java_only:
        if reference(("3", "languagelevel 3 eq")) != "true" or reference(("3", "false")) != "false":
            sys.exit("Ghostscript Level 3 or result check unavailable")
        ref, left = inventory(gs)
        current, right = inventory(java)
        native = {k for table in (ref, current) for k, v in table.items()
                  if v == "operatortype" and not k.startswith(".")}
        for name in sorted(names | native):
            report.writerow(["operator", name, ref.get(name, "-"), current.get(name, "-")])
        for category in sorted(left.keys() | right.keys()):
            a, b = left.get(category, set()), right.get(category, set())
            for key in sorted(a | b):
                report.writerow(["resource/" + category, key, int(key in a), int(key in b)])
        with ThreadPoolExecutor(args.jobs) as pool:
            expected = dict(zip(programs, pool.map(reference, programs.values()), strict=True))
    for key in programs:
        report.writerow(["case", key, expected[key], actual[key]])
    for name, ids in evidence.items():
        group = "binding" if name in BINDINGS else "dispatch"
        for key in ids:
            report.writerow([group + "/" + name, key, expected[key], actual[key]])
    failed = [k for k in actual if actual[k] != "true"]
    if failed:
        sys.exit(f"Failed JavaPostScript probes: {failed}")
    print(f"{len(evidence)} names covered by {len(programs)} probes", file=sys.stderr)


if __name__ == "__main__":
    main()
