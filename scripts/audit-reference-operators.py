#!/usr/bin/env python3
"""Compare the implementation inventory with installed Ghostscript operator names.

This is a supplementary discovery audit, NOT an Adobe reference oracle. Some
standard operators in Ghostscript are executable procedures, while some native
operators are extensions. Do not treat name intersection as conformance.
"""
from pathlib import Path
import argparse
import csv
import subprocess
import sys

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--gs", default="gs")
args = parser.parse_args()
root = Path(__file__).resolve().parents[1]
with (root / "docs/conformance.tsv").open() as source:
    inventory = {row["operator"]: row["status"] for row in csv.DictReader(source, delimiter="\t")}
with (root / "docs/ghostscript-classification.tsv").open() as source:
    classification = {row["operator"]: row["classification"] for row in csv.DictReader(source, delimiter="\t")}
program = "systemdict {dup type /operatortype eq {pop =} {pop pop} ifelse} forall quit"
reference = set(subprocess.run(
    [args.gs, "-q", "-dSAFER", "-dNODISPLAY", "-dBATCH", "-dNOPAUSE", "-c", program],
    check=True, capture_output=True, text=True, timeout=30
).stdout.splitlines())
# Exclude dot-prefixed internal native names; no other extension is assumed standard.
reference = {name for name in reference if not name.startswith(".")}
writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
writer.writerow(["operator", "inventory_status", "ghostscript_native"])
for name in sorted(reference | set(inventory)):
    writer.writerow([name, inventory.get(name, classification.get(name, "reference-only-unclassified")), str(name in reference).lower()])
registered = {name for name, state in inventory.items() if state != "missing"}
print(f"Registered: {len(registered)}; tracked missing: {sum(v == 'missing' for v in inventory.values())}; "
      f"Ghostscript non-dot native names: {len(reference)}; registered intersection: {len(registered & reference)}; "
      f"unclassified reference-only: {len(reference - set(inventory) - set(classification))}. No conformance percentage.", file=sys.stderr)
