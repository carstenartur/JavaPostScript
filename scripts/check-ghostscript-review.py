#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Validate the Adobe review and optionally compare a full live TSV to it."""
import argparse
from collections import Counter
import csv
import hashlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def rows(path):
    with path.open(encoding="utf-8", newline="") as source:
        yield from csv.DictReader(source, delimiter="\t")


def unique(records, column):
    indexed = {}
    for row in records:
        key = row[column]
        if not key or key in indexed:
            raise ValueError(f"Missing or duplicate {column} {key!r}")
        indexed[key] = row
    return indexed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("comparison", nargs="?", type=Path, help="output of compare-ghostscript.py")
    args = parser.parse_args()
    programs = unique((r for r in rows(ROOT / "src/browser/test/programs.tsv")
                       if "3" in r["levels"].split(",")), "id")
    for key, row in unique(rows(ROOT / "conformance/operator-probes.tsv"), "id").items():
        if key in programs:
            raise ValueError(f"Duplicate program {key}")
        programs[key] = row
    review = unique(rows(ROOT / "conformance/ghostscript-review.tsv"), "id")
    if len(review) != 316:
        raise ValueError("Expected the 316 cases from 7396387")
    decisions = Counter()
    for key, row in review.items():
        if row["before"] == "true" or not all(row.values()):
            raise ValueError(f"Incomplete or invalid review for {key}")
        digest = hashlib.sha256(programs[key]["program"].encode("utf-8")).hexdigest()
        if digest != row["program_sha256"]:
            raise ValueError(f"Review no longer describes {key}")
        decisions[row["decision"]] += 1
    print(f"{len(review)} reviewed", dict(sorted(decisions.items())))
    if args.comparison:
        live = unique((r for r in rows(args.comparison) if r["group"] == "case"), "key")
        if live.keys() != programs.keys():
            raise ValueError(f"Comparison inventory differs {live.keys() ^ programs.keys()}")
        changed = []
        for key, row in live.items():
            expected = review[key]["after"] if key in review else "true"
            if row["JavaPostScript"] != "true" or row["Ghostscript"] != expected:
                changed.append(key)
        if changed:
            raise SystemExit(f"Changed outcomes on this host {changed}")
        print(f"Matched {len(live)} live cases")


if __name__ == "__main__":
    main()
