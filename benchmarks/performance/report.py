"""Validate the complete warm suite and produce advisory GitHub annotations."""
import json
import math
import os
import sys
from pathlib import Path
from statistics import median

CASES = {("InterpreterBenchmark." + method, "iterations", "1000"): method
         for method in ("compileNumeric", "executeNumeric", "uncachedGlyphs", "renderSvg", "renderRaster")}
for fixture in ("raster-operators.eps", "ruler.eps"):
    CASES["WarmPngBenchmark.convert", "document", fixture] = fixture


def read(path):
    rows = {}
    for item in json.loads(path.read_text()):
        name = item["benchmark"].removeprefix("io.github.carstenartur.postscript.")
        (param,) = item["params"].items()
        label = CASES[name, *param]
        time = item["primaryMetric"]
        alloc = item["secondaryMetrics"]["gc.alloc.rate.norm"]
        if (item["mode"] != "avgt" or item["threads"] != 1 or item["forks"] != 1
                or item["warmupIterations"] != 4 or item["measurementIterations"] != 5
                or time["scoreUnit"] != "us/op" or alloc["scoreUnit"] != "B/op"
                or label in rows):
            raise ValueError(f"Unexpected JMH settings or duplicate in {path} for {label}")
        values = time["score"], alloc["score"]
        if not all(map(math.isfinite, values)) or values[0] <= 0 or values[1] < 0:
            raise ValueError(f"Invalid scores in {path} for {label}")
        rows[label] = values
    if set(rows) != set(CASES.values()):
        raise ValueError(f"Incomplete suite in {path}")
    return rows


def compare(base, head, threshold, floor=0):
    # A zero allocation baseline has no defined percentage change.
    ratios = [b / a - 1 if a else (math.inf if b else 0) for a, b in zip(base, head, strict=True)]
    count = sum(d > threshold + 1e-10 and b - a >= floor for a, b, d in zip(base, head, ratios))
    change = median(ratios)
    delta = f"{change:+.1%}" if math.isfinite(change) else "new"
    return delta, count


def report(folder, base, head):
    runs = {side: [read(folder / f"{side}-{i}.json") for i in range(1, 5)] for side in ("base", "head")}
    repo = os.environ.get("GITHUB_REPOSITORY", "carstenartur/JavaPostScript")
    url = f"https://github.com/{repo}"
    lines = ["# JavaPostScript · Warm JVM", "",
             f"[Base {base[:9]}]({url}/commit/{base}) → [candidate {head[:9]}]({url}/commit/{head})",
             "", "Four paired forks per case · Java 25 · one thread · FAST PNG · 72 dpi", "",
             "| Workload | Base µs/op | Candidate µs/op | Δ time | Candidate ops/s | Base B/op | Candidate B/op | Δ allocation | Signal |",
             "|---|---:|---:|---:|---:|---:|---:|---:|---|"]
    warnings = []
    summary = {}
    for label in CASES.values():
        (a, x), (b, y) = [list(zip(*(r[label] for r in runs[side]))) for side in ("base", "head")]
        dt, slow = compare(a, b, .05)
        dm, extra = compare(x, y, .10, 64)
        flags = []
        for metric, delta, count in (("time", dt, slow), ("allocation", dm, extra)):
            if count >= 3:
                flags.append(metric)
                warnings.append(f"{label} {metric} {delta} ({count}/4 pairs over threshold)")
        t = median(b)
        summary[label] = dict(us=t, bytes=median(y), time_delta=dt, allocation_delta=dm, flags=flags)
        lines.append(f"| {label} | {median(a):,.2f} | {t:,.2f} | {dt} | {1e6/t:,.1f} | "
                     f"{median(x):,.0f} | {median(y):,.0f} | {dm} | {', '.join(flags) or '—'} |")
    for warning in warnings:
        print(f"::warning title=JMH regression candidate::{warning}")
    lines += ["", f"**{len(warnings)} advisory signals**. A dash means insufficient evidence for a warning.",
              "", "Absolute values are medians. Deltas are medians of paired changes. Positive values mean more time or allocation.",
              "Throughput is the reciprocal of single-thread latency. B/op measures allocation, not peak memory.",
              "", f"[Method and thresholds]({url}/blob/{head}/benchmarks/performance/README.md)"]
    if "GITHUB_RUN_ID" in os.environ:
        lines.append(f" · [Run and raw measurements]({url}/actions/runs/{os.environ['GITHUB_RUN_ID']})")
    (folder / "README.md").write_text("\n".join(lines) + "\n")
    (folder / "summary.json").write_text(json.dumps(dict(base=base, head=head, cases=summary), indent=2) + "\n")


if __name__ == "__main__":
    report(Path(sys.argv[1]), *sys.argv[2:])
