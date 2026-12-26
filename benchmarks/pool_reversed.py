"""Combine two compare_local.py reports with the Java builds in opposite order."""
import argparse
import json
import math
from pathlib import Path
import statistics


def require(condition, message):
    if not condition:
        raise ValueError(message)


def pool(first, reverse):
    require(first["jar"] == reverse["baseline_jar"] and
            first["baseline_jar"] == reverse["jar"], "Expected reversed Java builds")
    for key in ("native", "samples", "warmup"):
        require(first[key] == reverse[key], f"Mismatched {key}")
    require(first["fixtures"] and first["fixtures"].keys() == reverse["fixtures"].keys(),
            "Different or empty fixture sets")
    result = dict(first, runs=2, fixtures={})
    order = ["baseline", "java", "gs", "gs", "java", "baseline"]
    swaps = {"baseline": "java", "java": "baseline", "gs": "gs"}
    for name, a in first["fixtures"].items():
        b = reverse["fixtures"][name]
        for key in ("sha256", "size", "final_rgb_mae"):
            require(a[key] == b[key], f"{name} differs in {key}")
        for run in (a, b):
            require([r["engine"] for r in run["rounds"]] == order, f"Unexpected order for {name}")
            for r in run["rounds"]:
                require(len(r["ms"]) == first["samples"] and r["ms"] and
                        all(math.isfinite(x) and x > 0 for x in r["ms"]), f"Invalid samples for {name}")
        rounds = a["rounds"] + [dict(r, engine=swaps[r["engine"]]) for r in b["rounds"]]
        fixture = dict(a, rounds=rounds)
        for engine in swaps:
            values = sorted(x for r in rounds if r["engine"] == engine for x in r["ms"])
            fixture[engine] = {"median": statistics.median(values), "mean": statistics.mean(values),
                               "p95": values[math.ceil(0.95 * len(values)) - 1]}
        result["fixtures"][name] = fixture
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("first", type=Path)
    parser.add_argument("reverse", type=Path)
    args = parser.parse_args()
    print(json.dumps(pool(json.loads(args.first.read_text(encoding="utf-8")),
                          json.loads(args.reverse.read_text(encoding="utf-8")))))
