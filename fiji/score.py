# SPDX-License-Identifier: MIT
"""Check all first-page samples printed by Compare.java, including failures."""
from pathlib import Path
import sys


def score(paths):
    seen = set()
    passed = exact = comparable = 0
    worst_mae = worst_ink = 0.0
    for path in paths:
        for line in Path(path).read_text(encoding="utf-8").splitlines():
            fields = line.split("\t")
            if not fields[0].isdigit():
                continue
            index = int(fields[0])
            if index in seen:
                raise ValueError(f"duplicate case {index}")
            seen.add(index)
            if len(fields) != 6 or fields[2] != fields[3]:
                print("unscored", line)
                continue
            width, height = map(int, fields[2].split("x"))
            error, ink = map(int, fields[4:])
            scale = 765 * width * height
            if min(width, height) <= 0 or not 0 < ink <= scale or not 0 <= error <= scale:
                raise ValueError(f"invalid measurements for {index}")
            comparable += 1
            worst_mae = max(worst_mae, error / scale)
            worst_ink = max(worst_ink, error / ink)
            exact += error == 0
            if 50 * error <= scale and 5 * error <= ink:
                passed += 1
            else:
                print("outside tolerance", line)
    if seen != set(range(1250)):
        raise ValueError("expected exactly cases 0 through 1249")
    print(f"comparable={comparable} passed={passed} exact={exact} "
          f"maxMAE={worst_mae:.4%} maxInkError={worst_ink:.4%}")
    return passed == len(seen)


if __name__ == "__main__":
    sys.exit(0 if score(sys.argv[1:]) else 1)
