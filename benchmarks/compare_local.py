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


def classpath(jar):
    # Older standalone releases and new thin JARs have different layouts.
    cp = jar.parent / "core.cp"
    if cp.is_file():
        return os.pathsep.join((str(jar), cp.read_text().strip()))
    return os.pathsep.join(map(str, [jar, *sorted(jar.parent.glob("document-*.jar"))]))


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
    if args.java_only:
        order = ("baseline", "java", "java", "baseline", "java", "baseline", "baseline", "java")
    if args.png_study:
        order = ("default", "baseline", "java", "gs", "gs", "java", "baseline", "default")
    rgba_digest = None
    png_digest = None
    for index, engine in enumerate(order):
        if engine != "gs":
            jar = args.baseline_jar if engine == "baseline" else args.jar
            target = directory / f"{index}.png"
            heap = ["-Xms256m", "-Xmx256m"] if args.java_only or args.png_study else []
            if args.png_study:
                profile = "DEFAULT" if engine == "default" else "FAST"
                heap.append(f"-Dpostscript.pngProfile={profile}")
            command = ["java", *heap, "-cp", os.pathsep.join((classpath(jar), str(directory.parent))),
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
        if args.java_only:
            current = digest(target)
            if png_digest is not None and current != png_digest:
                raise ValueError(f"Different final PNG bytes for {source}")
            png_digest = current
        if args.png_study:
            rounds[-1].update(png_sha256=digest(target), png_bytes=target.stat().st_size)
            if engine != "gs":
                with Image.open(target) as png:
                    current = hashlib.sha256(png.convert("RGBA").tobytes()).hexdigest()
                if rgba_digest is not None and current != rgba_digest:
                    raise ValueError(f"Different final RGBA pixels for {source}")
                rgba_digest = current
                rounds[-1]["rgba_sha256"] = current
        image = read_image(target, size)
        if engine in images and ImageChops.difference(images[engine], image).getbbox():
            raise ValueError(f"Inconsistent final pages for {engine} on {source}")
        if engine == "java" and "baseline" in images and ImageChops.difference(
                images["baseline"], image).getbbox():
            raise ValueError(f"Candidate changed rendered pixels for {source}")
        images[engine] = image
    result = {"sha256": digest(source), "size": size, "rounds": rounds}
    if args.java_only:
        result["png_sha256"] = png_digest
    else:
        difference = ImageChops.difference(images["java"], images["gs"])
        result["final_rgb_mae"] = sum(ImageStat.Stat(difference).mean) / 765
    for engine in images:
        times = sorted(v for r in rounds if r["engine"] == engine for v in r["ms"])
        result[engine] = {"median": statistics.median(times), "mean": statistics.mean(times),
                          "p95": times[math.ceil(0.95 * len(times)) - 1]}
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("native", type=Path, nargs="?", help="compiled libgs_persistent executable")
    parser.add_argument("--java-only", action="store_true", help="compare two Java builds in ABBA and BAAB order")
    parser.add_argument("--baseline-jar", type=Path, help="also measure an earlier build and require matching final pixels")
    parser.add_argument("--corpus", type=Path, default=Path("target/corpus"))
    parser.add_argument("--warmup", type=int, default=200)
    parser.add_argument("--samples", type=int, default=100)
    parser.add_argument("--png-study", action="store_true", help="compare DEFAULT, prior FAST, current FAST and libgs")
    parser.add_argument("--fixtures", nargs="+", choices=FIXTURES, default=FIXTURES)
    args = parser.parse_args()
    if len(set(args.fixtures)) != len(args.fixtures):
        parser.error("Choose each fixture once")
    if args.png_study and (args.java_only or not args.baseline_jar or not args.native):
        parser.error("--png-study requires --baseline-jar and a native executable without --java-only")
    if args.java_only and (not args.baseline_jar or args.native):
        parser.error("--java-only requires --baseline-jar and no native executable")
    if not args.java_only and not args.native:
        parser.error("Provide a native executable or select --java-only")
    if not 0 <= args.warmup <= 10000 or not 1 <= args.samples <= 10000:
        parser.error("Use 0–10000 warmups and 1–10000 samples")
    report = {"jar": digest(args.jar), "warmup": args.warmup,
              "samples": args.samples, "fixtures": {}}
    if args.java_only:
        report.update(mode="java-only", heap_mib=256)
    else:
        report["native"] = digest(args.native)
    if args.png_study:
        report.update(mode="png-study", heap_mib=256, profiles={"default": "DEFAULT", "baseline": "FAST", "java": "FAST"})
    if args.baseline_jar:
        report["baseline_jar"] = digest(args.baseline_jar)
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["javac", "-cp", classpath(args.jar), "-d", tmp,
                        Path(__file__).with_name("JavaBatch.java")], check=True)
        for name in args.fixtures:
            folder = Path(tmp) / name
            folder.mkdir()
            report["fixtures"][name] = compare(args, folder, args.corpus / (name + ".eps"))
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
