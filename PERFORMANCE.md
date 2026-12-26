# Performance on EPS and PostScript

JavaPostScript has workload-dependent latency. The measurements below cover
file-to-PNG conversion in a running JVM and an initialized Ghostscript process.
They do not measure browser performance, PDF export or cold command startup.

## Local comparison on 2026-12-26

The [local protocol](BENCHMARKS.md#local-eps-comparison) used Temurin
25.0.5+8 and Ghostscript 10.05.1 on Linux x86-64, AMD EPYC 9V74, in a shared
environment. The native harness linked against the installed libgs.so.10.
For each EPS the first run used #213, candidate, Ghostscript,
Ghostscript, candidate, #213. The second run swapped the two Java builds.
Every process performed 200 warmups and 100 timed conversions. The table
pools 400 timings per engine per file and reports medians and p95.
Change is relative to #213 with negative values indicating shorter waits.
RGB MAE is the normalized final image difference against Ghostscript
after compositing over white. Inputs came from corpus artifact 17894227006.

| EPS | #213 ms | Candidate ms | Change | GS ms | Candidate p95 ms | GS p95 ms | RGB MAE |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| dvips-typesetting | 6.723 | 6.204 | -7.7% | 5.203 | 9.453 | 6.157 | 0.017549 |
| gnuplot-lines | 2.984 | 2.850 | -4.5% | 3.415 | 6.941 | 3.965 | 0.010212 |
| graphviz-graph | 2.186 | 2.257 | +3.3% | 2.813 | 4.262 | 3.118 | 0.018947 |
| inkscape-shapes | 1.472 | 1.443 | -2.0% | 1.464 | 3.157 | 1.677 | 0.006884 |
| matplotlib-lines | 2.000 | 1.969 | -1.5% | 1.764 | 3.578 | 2.067 | 0.007958 |

The pooled dvips median fell by 7.7%. The first run alone suggested 13.4%,
but reversing the order reduced that advantage. Graphviz had a 3.3% higher
median than #213. The candidate had a higher p95 than Ghostscript on all
five files. Median latency alone understates the long waits.

The final Java outputs matched the baseline pixel for pixel on white for
all five documents in both runs. These are measurements on a shared machine.
Small differences can reflect scheduling. Java and Ghostscript differ in
font handling, rasterization, compression and output naming.

The [raw timings](benchmarks/eps-stream-2026-12-26.json) include both JAR
digests and fixture hashes. The [earlier run](benchmarks/eps-dispatch-2026-12-26.json)
compared #213 to #212. Browser results and package digests appear in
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
Both builds share the 18 operator groups. The candidate uses a sliding
byte array and avoids journaling individual string bytes. Further work should distinguish glyph construction from
other execution costs. For raster-heavy jobs, track allocation, peak resident
memory, latency and output size. Check generated pixels and PostScript errors
on the same inputs before changing defaults.
