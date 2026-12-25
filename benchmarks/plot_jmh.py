"""Generate SVG history charts from ordered label=JMH-JSON arguments."""
import argparse
import json
import math
from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("runs", nargs="+", help="ordered label=path pairs")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    groups = {}
    labels = []
    for run in args.runs:
        label, path = run.split("=", 1)
        if label in labels:
            raise ValueError("Duplicate run label: " + label)
        labels.append(label)
        for row in json.loads(Path(path).read_text()):
            metrics = {"time": row["primaryMetric"]}
            if "gc.alloc.rate.norm" in row.get("secondaryMetrics", {}):
                metrics["allocation"] = row["secondaryMetrics"]["gc.alloc.rate.norm"]
            for kind, metric in metrics.items():
                key = (row["benchmark"], tuple(sorted(row.get("params", {}).items())),
                       row["mode"], kind, metric["scoreUnit"])
                score = metric["score"]
                if not math.isfinite(score):
                    continue
                series = groups.setdefault(key, {})
                if label in series:
                    raise ValueError("Duplicate measurement: " + str(key))
                error = metric.get("scoreError")
                series[label] = (score, error if isinstance(error, (int, float)) and math.isfinite(error) and error >= 0 else None)
    if not groups:
        raise ValueError("No finite JMH results")
    for index, (key, values) in enumerate(sorted(groups.items())):
        benchmark, params, mode, kind, unit = key
        fig, ax = plt.subplots(figsize=(8, 4))
        scores = [values.get(label, (float("nan"), None))[0] for label in labels]
        ax.plot(range(len(labels)), scores, marker="o")
        for i, label in enumerate(labels):
            if label in values and values[label][1] is not None:
                ax.errorbar(i, values[label][0], yerr=values[label][1], fmt="none", capsize=4)
        ax.set_xticks(range(len(labels)), labels, rotation=25, ha="right")
        ax.set_ylabel(unit)
        ax.set_title(benchmark.rsplit(".", 2)[-2] + "." + benchmark.rsplit(".", 1)[-1]
                     + "\n" + ", ".join(f"{k}={v}" for k, v in params))
        ax.grid(axis="y", alpha=.25)
        fig.tight_layout()
        fig.savefig(args.output / f"{index:03d}-{kind}.svg")
        plt.close(fig)

if __name__ == "__main__":
    main()
