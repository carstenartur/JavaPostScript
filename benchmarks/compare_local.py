"""Measure persistent EPS-to-PNG conversion on trusted local fixtures only."""
import argparse
import hashlib
import json
import math
import os
from pathlib import Path
import re
import statistics
import subprocess
import tempfile

from PIL import Image, ImageChops, ImageStat

FIXTURES = ("dvips-typesetting", "gnuplot-lines", "graphviz-graph",
            "inkscape-shapes", "matplotlib-lines")


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read_image(path, size):
    with Image.open(path) as image:
        if image.size != size:
            raise ValueError(f"{path} dimensions {image.size}, expected {size}")
        paper = Image.new("RGBA", size, "white")
        result = Image.alpha_composite(paper, image.convert("RGBA")).convert("RGB")
        if result.getextrema() == ((255, 255),) * 3:
            raise ValueError(f"Empty page in {path}")
        return result


def compare(args, directory, source):
    bounds = re.search(rb"^%%BoundingBox:\s*(-?\d+) +(-?\d+) +(-?\d+) +(-?\d+)",
                       source.read_bytes(), re.MULTILINE)
    if not bounds:
        raise ValueError(f"Missing integer bounding box in {source}")
    x, y, right, top = map(int, bounds.groups())
    size = right - x, top - y
    counts = [str(args.warmup), str(args.samples)]
    images, rounds = {}, []
    order = ("java", "gs", "gs", "java")
    if args.baseline_jar:
        order = ("baseline", *order, "baseline")
    for index, engine in enumerate(order):
        if engine != "gs":
            jar = args.jar if engine == "java" else args.baseline_jar
            target = directory / f"{index}.png"
            command = ["java", "-cp", os.pathsep.join(map(str, (jar, directory.parent))),
                       "JavaBatch", source, target, *counts]
        else:
            target = directory / f"{index}-{args.warmup + args.samples}.png"
            command = [args.native.resolve(), source.resolve(), directory / f"{index}-%d.png",
                       f"{size[0]}x{size[1]}", f"{-x} {-y}", *counts]
        output = subprocess.check_output(command, text=True, timeout=600)
        values = [float(row.split()[1]) for row in output.splitlines() if re.match(r"^\d+\t", row)]
        if len(values) != args.samples or any(not math.isfinite(v) or v <= 0 for v in values):
            raise ValueError(f"Invalid timings for {engine} on {source}")
        rounds.append({"engine": engine, "ms": values})
        image = read_image(target, size)
        if engine in images and ImageChops.difference(images[engine], image).getbbox():
            raise ValueError(f"Inconsistent final pages for {engine} on {source}")
        if engine == "java" and "baseline" in images and ImageChops.difference(
                images["baseline"], image).getbbox():
            raise ValueError(f"Candidate changed rendered pixels for {source}")
        images[engine] = image
    difference = ImageChops.difference(images["java"], images["gs"])
    result = {"sha256": digest(source), "size": size, "rounds": rounds,
              "final_rgb_mae": sum(ImageStat.Stat(difference).mean) / 765}
    for engine in images:
        times = sorted(v for r in rounds if r["engine"] == engine for v in r["ms"])
        result[engine] = {"median": statistics.median(times), "mean": statistics.mean(times),
                          "p95": times[math.ceil(0.95 * len(times)) - 1]}
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("native", type=Path, help="compiled libgs_persistent executable")
    parser.add_argument("--baseline-jar", type=Path, help="also measure an earlier build and require matching final pixels")
    parser.add_argument("--corpus", type=Path, default=Path("target/corpus"))
    parser.add_argument("--warmup", type=int, default=200)
    parser.add_argument("--samples", type=int, default=100)
    args = parser.parse_args()
    if not 0 <= args.warmup <= 10000 or not 1 <= args.samples <= 10000:
        parser.error("Use 0–10000 warmups and 1–10000 samples")
    report = {"jar": digest(args.jar), "native": digest(args.native), "warmup": args.warmup,
              "samples": args.samples, "fixtures": {}}
    if args.baseline_jar:
        report["baseline_jar"] = digest(args.baseline_jar)
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["javac", "-cp", args.jar, "-d", tmp,
                        Path(__file__).with_name("JavaBatch.java")], check=True)
        for name in FIXTURES:
            folder = Path(tmp) / name
            folder.mkdir()
            report["fixtures"][name] = compare(args, folder, args.corpus / (name + ".eps"))
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
