"""Summarize warm Java JMH and initialized libgs samples without pooling protocols."""
import json
import math
import statistics
import sys
from pathlib import Path

root = Path(sys.argv[1])
print("fixture\tjava_mean_ms\tjava_error_ms\tgs_mean_ms\tgs_median_ms\tgs_p95_ms\tgs_over_java")
for row in json.loads((root / "java.json").read_text()):
    name = Path(row["params"]["document"]).stem
    metric = row["primaryMetric"]
    scale = {"us/op": 0.001, "ms/op": 1, "ns/op": 0.000001}[metric["scoreUnit"]]
    java = metric["score"] * scale
    error = metric["scoreError"] * scale
    samples = [line.split("\t") for line in (root / (name + ".tsv")).read_text().splitlines()]
    assert len(samples) == 100
    assert [int(index) for index, _ in samples] == list(range(100))
    values = sorted(float(value) for _, value in samples)
    assert all(math.isfinite(v) and v > 0 for v in values)
    assert math.isfinite(java) and java > 0
    mean = statistics.mean(values)
    print(f"{name}\t{java:.6f}\t{error:.6f}\t{mean:.6f}\t{statistics.median(values):.6f}\t{values[94]:.6f}\t{mean/java:.6f}")
