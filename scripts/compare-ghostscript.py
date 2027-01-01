#!/usr/bin/env python3
"""Compare live inventories and selected portable Level 3 probes with local Ghostscript."""
# SPDX-License-Identifier: MIT
import csv
import os
from pathlib import Path
import subprocess
import sys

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


def cases():
    # Keep host files, devices and job control out of the reference process.
    families = set("logic operand arith seq bytes affine flag convert flow".split())
    with (root / "src/browser/test/programs.tsv").open() as source:
        for row in csv.DictReader(source, delimiter="\t"):
            if "3" in row["levels"] and row["id"].split(".")[0] in families:
                yield row["id"], row["program"]


def main():
    report = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    report.writerow(["group", "key", "Ghostscript", "JavaPostScript"])
    ref, left = inventory(gs)
    current, right = inventory(java)
    with (root / "docs/conformance.tsv").open() as source:
        names = {r["operator"] for r in csv.DictReader(source, delimiter="\t")}
    for table in (ref, current):
        names.update(k for k, v in table.items() if v == "operatortype" and not k.startswith("."))
    for name in sorted(names):
        report.writerow(["operator", name, ref.get(name, "-"), current.get(name, "-")])
    for category in sorted(left.keys() | right.keys()):
        a, b = left.get(category, set()), right.get(category, set())
        for key in sorted(a | b):
            report.writerow(["resource/" + category, key, int(key in a), int(key in b)])
    ids, probes = zip(*cases())
    # Each reference probe restores dictionaries, graphics state and VM. Clear operators
    # inside the probe must not remove our save object.
    programs = ["save /auditSave exch def { <" + p.encode("ascii").hex() + "> cvx exec } stopped "
                "{ (error) = } { count 1 eq { true eq = } { (false) = } ifelse } ifelse "
                "clear cleardictstack auditSave restore" for p in probes]
    expected = run(gs, "\n".join(programs) + "\n")
    actual = run(java + ["cases"], "\n".join(probes) + "\n")
    for key, a, b in zip(ids, expected, actual, strict=True):
        report.writerow(["case", key, a, b])


if __name__ == "__main__":
    main()
