"""Plot fresh-process EPS phase timing history."""
import argparse
import csv
from collections import defaultdict
from pathlib import Path
from statistics import median
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Separate historical and streaming schemas instead of comparing incompatible I/O buckets.
PHASES = ("init_ns", "read_ns", "dsc_ns", "interpret_ns", "path_ns", "dsc_io_ns", "interpret_io_ns", "raster_ns", "png_ns")
def read(path):
    groups = defaultdict(list)
    with open(path, encoding="utf-8", newline="") as stream:
        for row in csv.DictReader(stream, delimiter="\t"):
            values = [int(row[k]) if k in row else float("nan") for k in PHASES]
            observed = [v for v in values if v == v]
            wall = int(row["wall_ns"])
            if min(observed) < 0 or wall < sum(observed):
                raise ValueError(f"Invalid phase timing: {row}")
            groups[row["document"]].append([v / 1e6 for v in values + [wall - sum(observed)]])
    if not groups:
        raise ValueError("No phase measurements")
    return {name: [median(col) for col in zip(*rows)] for name, rows in groups.items()}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("inputs", nargs="+", help="label=TSV in chronological order")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    history = [(label, read(path)) for label, path in (item.split("=", 1) for item in args.inputs)]
    for document in sorted(set().union(*(data.keys() for _, data in history))):
        fig, ax = plt.subplots(figsize=(8, 4))
        labels = [label for label, _ in history]
        for i, phase in enumerate(PHASES + ("external_residual",)):
            ax.plot(labels, [data[document][i] if document in data else float("nan") for _, data in history], marker="o", label=phase.removesuffix("_ns"))
        ax.set(title=document, ylabel="Median phase time (ms)")
        ax.legend(ncol=2)
        fig.tight_layout()
        fig.savefig(args.output / (Path(document).stem + ".svg"))
        plt.close(fig)

if __name__ == "__main__":
    main()
