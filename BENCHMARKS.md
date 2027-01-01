# Measuring JavaPostScript

See [current measurements and limitations](PERFORMANCE.md) before comparing
engines. Performance workflows are opt-in. The normal build excludes JMH.

## Interactive stepping

[Warm forward stepping](benchmarks/debugger/README.md) compares repeated
fresh replays with one typed debugger session over identical stops.
This measures VM inspection work on the JVM. Browser interaction, drawing
and cold process startup have different costs.

## JVM and Ghostscript at 600 dpi

The [paired first-page protocol](benchmarks/ps600/README.md) fixes the
1,250-input manifest, page geometry, host resources, CPU allocation and
comparison thresholds. The measurements include process startup and RGB
output. Keep these separate from warm runs, PNG timings and browser studies.
The normal build does not download the corpus or repeat this measurement.

## Local EPS comparison

Use JDK 25, Python 3 with Pillow, a C compiler and the Ghostscript development
headers and library. Use trusted inputs from the [EPS corpus](corpus/).
The native driver executes PostScript. Build it locally and keep it outside
the runtime packages.

```sh
mvn -B clean verify
# Populate target/corpus with the five EPS files after cleaning.
cc -O2 benchmarks/libgs_persistent.c -lgs -o target/libgs_persistent
python3 benchmarks/compare_local.py target/java-postscript-0.1.0-alpha.6.jar \
  target/libgs_persistent --corpus target/corpus > target/paired.json
```

The driver runs Java, libgs, libgs and Java in separate processes for each
fixture. Each process warms up for 200 conversions and times 100 more by
default. Set `--warmup` and `--samples` to change both engines together.
Add `--baseline-jar /path/to/previous.jar` to run a prior Java build
before and after the four rounds. The driver requires identical final
pixels for the Java builds after compositing over white. Use an earlier
binary that accepts the same JavaBatch entry point and arguments.
Keep the JSON with raw times, SHA-256 digests, dimensions, final-page RGB
differences and summary statistics. Record the revision, OS, CPU, JDK,
Ghostscript version, font setup and machine load separately.

Both engines read the EPS, render at 72 dpi and write PNG. The script checks
final output dimensions, blank images and repeatability across the two
rounds. It composites transparency over white before comparing final pixels.
Review the differences before interpreting times. The check does not inspect
every intermediate page. Java overwrites one output path, whereas Ghostscript
uses numbered files. Rasterization, font handling and compression can differ.
The scores include file I/O and exclude host startup.

## Checking run order

Repeat the local command with the two JAR arguments exchanged. Keep the
native binary, corpus, sample counts and machine settings unchanged.
Use `python3 benchmarks/pool_reversed.py first.json reverse.json > combined.json`
to label the builds according to the first run and recompute pooled
statistics from individual timings. The script checks reversed JAR identities,
input hashes, image sizes, mean pixel errors, process order and counts.
Inspect each round as well as the pooled result.

## JMH

```sh
mvn -B -Pbenchmarks,benchmark-smoke verify exec:exec@jmh
mvn -B -Pbenchmarks clean verify exec:exec@jmh
```

Use the smoke configuration to check instrumentation only. The full command
writes `target/jmh-results.json`. See [development options](DEVELOPMENT.md)
and [charts](benchmarks/CHARTS.md). Separate parser, execution, graphics,
raster, PNG and whole-document costs. Use matched baselines and report
uncertainty and allocation rates. Retain dated reports with their revisions.

## Isolating Java changes

To compare two local JARs without native compilation, use the same five
fixtures, JDK 25 and Python with Pillow. Keep builds and other CPU-intensive
work out of the measurement window.

```sh
python3 benchmarks/compare_local.py "$NEXT" --java-only --baseline-jar "$BASE" \
  --warmup 400 --samples 300 > target/java-paired.json
```

Each document runs in eight fresh JVMs with a fixed 256 MiB heap. The order
is ABBA then BAAB, where A is the baseline. This yields 1,200 timed conversions
per build for the settings above. The driver requires byte-identical final
PNGs across all eight processes, including transparency. Compare median and
p95 across the pooled measurements and inspect per-process variation.
The JSON already contains both orders. Use `pool_reversed.py` only for
the separate native comparison protocol.

## Comparing PNG profiles

Use the native driver and corpus above with two JARs supporting the
`postscript.pngProfile` property.

```sh
python3 benchmarks/compare_local.py "$NEXT" target/libgs_persistent \
  --baseline-jar "$BASE" --png-study --warmup 300 --samples 200 > target/png-study.json
```

For each fixture the driver runs candidate DEFAULT (`default`), previous FAST
(`baseline`), candidate FAST (`java`) and Ghostscript (`gs`), then repeats in
reverse order. Each Java process has a fixed 256 MiB heap. All final Java
pages must have identical decoded RGBA, including color under transparent
pixels. The JSON records file sizes and hashes for each round. Compare sizes
as well as times. Ghostscript uses a separate rasterizer and RGB output.

## Embedded PNG encoding in SVG

Use two absolute JAR paths in BASE and NEXT. Run the same probe in four
fresh JVMs in ABBA order. Redirect the output to files under target/.

```sh
mkdir -p target/probe
javac -cp "$BASE" -d target/probe benchmarks/EmbeddedPng.java
i=0
for jar in "$BASE" "$NEXT" "$NEXT" "$BASE"; do
  i=$((i+1))
  java -Xms256m -Xmx256m -cp "$jar:target/probe" \
    io.github.carstenartur.postscript.render.EmbeddedPng >"target/embedded-$i.txt"
done
```

Each line gives the raster format, elapsed nanoseconds and PNG array hash.
Check hashes across runs and run EmbeddedPngTest for decoded pixel equality.
Each format uses a seeded 2051 by 32 raster, 20 warmups and 40 timed
encodes per JVM. Report median and p95 separately by format. This isolates
PNG encoding and excludes parsing, Base64 encoding and SVG serialization.
