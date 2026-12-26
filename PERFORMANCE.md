# Performance on EPS and PostScript

JavaPostScript has workload-dependent latency. The measurements below cover
file-to-PNG conversion in a running JVM and an initialized Ghostscript process.
They do not measure browser performance, PDF export or cold command startup.

## Local comparison on 2026-12-26

The [local protocol](BENCHMARKS.md#local-eps-comparison) used Temurin
25.0.5+8 and Ghostscript 10.05.1 on Linux x86-64, AMD EPYC 9V74, in a shared
environment. The native harness linked against the installed libgs.so.10.
For each EPS the process order was #212, candidate, Ghostscript,
Ghostscript, candidate, #212. Each process used 200 warmups and 100 timed
conversions. Times are medians across the two rounds except for the p95
column. Change measures candidate latency relative to the #212 JAR in
the same run. Negative values mean shorter waits. The final RGB error
is normalized to 0–1 against Ghostscript after compositing over white.
Inputs came from corpus artifact 17894227006.

| EPS | #212 ms | Candidate ms | Change | GS ms | Candidate p95 ms | RGB MAE |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| dvips-typesetting | 13.054 | 6.636 | -49.2% | 5.364 | 7.857 | 0.017549 |
| gnuplot-lines | 3.793 | 3.002 | -20.9% | 3.374 | 7.596 | 0.010212 |
| graphviz-graph | 2.404 | 2.276 | -5.3% | 2.878 | 3.273 | 0.018947 |
| inkscape-shapes | 1.472 | 1.470 | -0.1% | 1.444 | 2.576 | 0.006884 |
| matplotlib-lines | 2.081 | 1.992 | -4.3% | 1.803 | 3.294 | 0.007958 |

Both rounds show lower Java latency for dvips and Gnuplot. Ghostscript
still finished dvips about 1.27 ms sooner at the median. Gnuplot had a
lower Java median but a longer tail. Inkscape and Matplotlib changed order
between Java builds across rounds. Their pooled medians are weak evidence.

The final Java outputs matched the baseline pixel for pixel on white for all
five documents. Both final pages within each engine also matched. These are
two rounds on a shared machine. Small differences can reflect scheduling.
Java and Ghostscript differ in font handling, rasterization, compression
and output naming. These results do not isolate the effect of one code change.

The [raw timings](benchmarks/eps-dispatch-2026-12-26.json) include both JAR
digests and fixture hashes. The [earlier run](benchmarks/eps-paired-2026-12-26.json)
measured #212 separately. Browser results and package digests appear in
the [release notes](docs/RELEASE-NOTES.md#build-evidence).

## Other workloads

- [High-resolution images](benchmarks/raster-persistent-2026-12-25.md)
  took Java 45.4%, 29.5% and 5.8% longer at 720p, 1080p and UHD in the
  cited revision. These figures include PNG output.
- [Fresh commands](benchmarks/ghostscript-recomparison-2026-12-25.md)
  include startup on both sides. A running Java service invoking a new
  Ghostscript process for each job is a different comparison.
- [Earlier persistent results](benchmarks/current-persistent-2026-12-25.md)
  used JMH and a separate native sampling protocol. The runner and revision
  differ from the local comparison. Do not infer a regression from those
  numbers alone.

## Implementation and measurement priorities

Compiled programs store compact instruction arrays. The operand stack
separates numbers from references. The default dictionary stack has a direct
lookup path that still observes shadowing. Packed paths, streaming inputs,
page sinks and per-job glyph caches reduce retained work in supported paths.
Disjoint CID ranges use binary search. Exact CMYK table nodes bypass
interpolation. No end-to-end speedup is attributed to these changes.

A diagnostic dvips phase run placed most baseline time in interpretation.
The candidate separates dispatch into 18 groups and skips redundant
font-cache clears. Further work should distinguish glyph construction from
other execution costs. For raster-heavy jobs, track allocation, peak resident
memory, latency and output size. Check generated pixels and PostScript errors
on the same inputs before changing defaults.
