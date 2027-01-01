"""Run the original level 3 predicates against a local Ghostscript executable."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
PROGRAMS = ROOT / "src/browser/test/programs.tsv"
sys.path.insert(0, str(ROOT / "scripts"))
from ghostscript_cases import reference


def run(source):
    result = reference(("3", source))
    return {"true": "match", "false": "different result"}.get(result, result)


def main():
    if run("languagelevel 3 eq") != "match" or run("false") != "different result":
        sys.exit("Expected an external Level 3 interpreter and a working result check")
    count = matched = 0
    print("id\tkind\tresult")
    for line in PROGRAMS.read_text(encoding="ascii").splitlines()[1:]:
        name, levels, kind, source = line.split("\t")
        if "3" not in levels.split(","):
            continue
        result = run(source)
        print(name, kind, result, sep="\t")
        count += 1
        matched += result == "match"
    if not count:
        sys.exit("No Level 3 predicates found")
    # Disagreement warrants review against the PLRM, including device capabilities.
    print(f"{matched} of {count} matched the project expectation", file=sys.stderr)


if __name__ == "__main__":
    main()
