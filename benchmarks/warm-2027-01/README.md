# EPS to PNG with initialized engines · 1 January 2027

Independent measurements by the JavaPostScript project. Artifex Software
did not sponsor or endorse this comparison. Ghostscript serves as an
external reference. The results describe four small EPS inputs at 72 dpi.

| Input | Pixels | JavaPostScript median / p95 (ms) | Ghostscript median / p95 (ms) | RGB MAE |
|---|---:|---:|---:|---:|
| Graphviz | 154 × 188 | 3.696 / 7.704 | 5.390 / 12.150 | 1.266% |
| Inkscape | 174 × 114 | 2.702 / 10.322 | 2.565 / 3.434 | 0.688% |
| Matplotlib | 216 × 144 | 2.713 / 10.763 | 3.036 / 9.354 | 0.617% |
| dvips | 202 × 75 | 14.907 / 29.744 | 12.682 / 32.498 | 1.274% |

Each engine had lower median latency on two inputs. The sum of the four
medians was 24.018 ms for JavaPostScript and 23.674 ms for Ghostscript.
The 1.5% difference is small relative to observed variability. For example,
the Java dvips round medians were 16.029 and 11.689 ms. These observations
do not establish an overall speed ranking. Gnuplot was unavailable.
This sample cannot predict 600 dpi throughput or language conformance.

## Conditions and limits

- Linux x86-64, AMD EPYC 9V74, shared host. JavaPostScript
  [7438994](https://github.com/carstenartur/JavaPostScript/commit/743899421c8e7a7b89a152e90e5f5e7c296602bf)
  on Zulu OpenJDK 25.0.5.1, 256 MiB fixed heap, one active JVM processor,
  FAST PNG. Ghostscript 10.05.1 via libgs, png16m, graphics and text
  antialiasing at 4 bits. One job at a time. No matched OS CPU or memory
  limits. Wall time includes input, interpretation, rasterization, encoding
  and file output. Java reuses an output path and libgs numbers its files.
- Per fixture, two Java and two libgs processes in Java, libgs, libgs, Java
  order. Each process initialized once, warmed for 300 conversions and timed
  200 more. The harness also ran Java revision b7fe9e2 before and after the
  block as a pixel control. Its times are excluded from both columns.
- [Samples in milliseconds](samples.json) include input and binary SHA-256
  hashes. Pool the 400 observations per engine and input for the median
  and nearest-rank p95. Compare final nonblank RGB images composited on
  white. MAE is the mean absolute channel difference divided by 255.
  Pixel differences remain, so output quality is not identical.
- [Generated fixtures](../../corpus/README.md) used Graphviz 2.42.4,
  Inkscape 1.4, Matplotlib 3.10.8 and dvips 2024.1 with Computer Modern
  Type 1 fonts. Generator versions, dates and fonts can change input hashes.

## Repeating the measurement

Use [the local protocol](../../BENCHMARKS.md#local-eps-comparison) with
the two revisions built in separate checkouts, each with its runtime
classpath in target/core.cp. Use the current harness with the measured
JARs. Set BASE_JAR and CANDIDATE_JAR to their paths. Generate the EPS
inputs once. The original host used the installed libgs.so.10 with local
API declarations. With the development headers installed run

```sh
cc -O2 benchmarks/libgs_persistent.c -lgs -o target/libgs_persistent
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx256m -Xms256m -Dpostscript.pngProfile=FAST"
python3 benchmarks/compare_local.py "$CANDIDATE_JAR" target/libgs_persistent \
  --baseline-jar "$BASE_JAR" --warmup 300 --samples 200 \
  --fixtures graphviz-graph inkscape-shapes matplotlib-lines dvips-typesetting \
  > target/paired.json
```
