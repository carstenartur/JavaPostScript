"""Run the original level 3 predicates against a local Ghostscript executable."""
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
PROGRAMS = ROOT / "src/browser/test/programs.tsv"
CHECK = "count 1 eq { true eq } { clear false } ifelse == quit"


def run(source):
    try:
        job = subprocess.run(
            ["gs", "-q", "-dSAFER", "-dNODISPLAY", "-dBATCH", "-dNOPAUSE",
             "-dLanguageLevel=3", "-c", source, "-c", CHECK],
            stdin=subprocess.DEVNULL, capture_output=True, timeout=10,
        )
    except subprocess.TimeoutExpired:
        return "timeout"
    if job.returncode:
        error = re.search(rb"Error: /([a-z]+)", job.stdout)
        return error[1].decode("ascii") if error else f"exit {job.returncode}"
    output = job.stdout.splitlines()
    return "match" if output and output[-1] == b"true" else "different result"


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
