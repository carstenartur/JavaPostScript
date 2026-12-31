"""Compare prebuilt -Pbrowser worktrees on Linux with JDK 25 and Node 24.

    python3 benchmarks/normal_svg.py BASE_WORKTREE HEAD_WORKTREE

Both sides must be built with mvn -Pbrowser -DskipTests clean package.
Times exclude startup, loading, SVG checks and communication. The paired
interval describes within-run variation only. Repeat on a quiet machine
with fresh processes to investigate small effects.
"""
import base64
import contextlib
import math
import os
from pathlib import Path
import statistics
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent
# Orbit and Stack lab variants, a clipped tile grid and a long sine path.
SOURCES = (
    "/square {dup mul} bind def /side 12 square def 240 240 translate "
    "4 {8 8 side side rectfill 90 rotate} repeat",
    "240 240 translate 2 setlinewidth 48 {newpath 38 0 moveto "
    "80 265 226 185 202 0 curveto stroke 7.5 rotate} repeat",
    "/tile {dup 20 mod 20 mul exch 20 idiv 20 mul 18 18 rectfill} bind def "
    "10 10 400 200 rectclip 0 1 199 {tile} for",
    "0 0 moveto 1 1 512 {dup 3 mul sin 80 mul 200 add lineto} for stroke",
)
BATCH = 16
WARMUP = 5
BLOCKS = 10
JOBS = BATCH * len(SOURCES)


def classpath(tree):
    output = Path(tree) / "target/browser-build"
    cp = output / "core.cp"
    return str(output / "classes") + (os.pathsep + cp.read_text().strip() if cp.is_file() else "")


def command(engine, tree, classes):
    if engine == "java":
        return ["java", "-Xbatch", "-XX:ActiveProcessorCount=1", "-XX:+UseSerialGC",
                "-Xms256m", "-Xmx256m", "-cp", os.pathsep.join((str(classes), classpath(tree))),
                "NormalSvg", *SOURCES]
    return ["node", str(HERE / "normal-svg.mjs"), engine, f"{tree}/target/browser", *SOURCES]


@contextlib.contextmanager
def worker(args):
    with subprocess.Popen(args, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True) as proc:
        try:
            yield proc
        finally:
            proc.stdin.close()
            try:
                proc.wait(timeout=3)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
            if proc.returncode:
                raise RuntimeError(f"{args[0]} failed with exit code {proc.returncode}")


def sample(proc):
    print(BATCH, file=proc.stdin, flush=True)
    cpu, wall, allocated = map(int, proc.stdout.readline().split())
    if min(cpu, wall) <= 0 or allocated < 0:
        raise RuntimeError("Unavailable timing or allocation counter")
    return cpu / JOBS, wall / JOBS, allocated / JOBS


def summary(blocks, metric, index, divisor):
    # Each ABBA (or BAAB) block supplies one paired observation. Report a
    # geometric mean ratio and two-sided Student t interval on log ratios.
    a, b = ([pair[side][index] / divisor for pair in blocks] for side in range(2))
    changes = [math.log(y / x) for x, y in zip(a, b)]
    avg = statistics.mean(changes)
    radius = 2.262 * statistics.stdev(changes) / math.sqrt(BLOCKS)  # 9 df
    print(f"  {metric}/job A={statistics.mean(a):.2f} B={statistics.mean(b):.2f} "
          f"B/A={math.exp(avg):.4f} 95% CI [{math.exp(avg-radius):.4f},{math.exp(avg+radius):.4f}]")


def measure(engine, before, after, classes):
    with worker(command(engine, before, classes)) as a, worker(command(engine, after, classes)) as b:
        for i in range(len(SOURCES)):
            x, y = [base64.b64decode(p.stdout.readline().strip(), validate=True) for p in (a, b)]
            if x != y or not x.startswith(b"<svg") or b"<path " not in x:
                raise RuntimeError(f"Different or empty SVG for {engine} fixture {i}")
        blocks = []
        for n in range(-WARMUP, BLOCKS):
            order = (a, b, b, a) if n % 2 == 0 else (b, a, a, b)
            times = {a: [], b: []}
            for p in order:
                times[p].append(sample(p))
            if n >= 0:
                blocks.append([[statistics.mean(column) for column in zip(*times[p])] for p in (a, b)])
    print(engine, "identical SVG, paired CPU ns/job (A,B)",
          [(round(a[0]), round(b[0])) for a, b in blocks])
    summary(blocks, "CPU us", 0, 1000)
    summary(blocks, "wall us", 1, 1000)
    if engine == "java":
        summary(blocks, "allocated bytes", 2, 1)


def main(before, after):
    cpu = min(os.sched_getaffinity(0))
    os.sched_setaffinity(0, {cpu})
    print(f"CPU {cpu}, per engine per revision: {2*WARMUP*JOBS} warmup + {2*BLOCKS*JOBS} measured jobs, "
          "100000 units/job. Java main thread, Node thread CPU when available, otherwise process CPU.")
    print("A", before, "B", after, flush=True)
    subprocess.run(["java", "-version"], check=True)
    subprocess.run(["node", "--version"], check=True)
    with tempfile.TemporaryDirectory() as classes:
        subprocess.run(["javac", "-cp", classpath(before),
                        "-d", classes, HERE / "NormalSvg.java"], check=True)
        for engine in ("java", "js", "wasm"):
            measure(engine, before, after, classes)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(*(Path(p).resolve() for p in sys.argv[1:]))
