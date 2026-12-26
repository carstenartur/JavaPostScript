# Performance on EPS and PostScript

JavaPostScript has workload-dependent latency. The measurements below cover
file-to-PNG conversion in a running JVM and an initialized Ghostscript process.
They do not measure browser performance, PDF export or cold command startup.

## Local comparison on 2026-12-26

The [local protocol](BENCHMARKS.md#local-eps-comparison) used Temurin
25.0.5+8 and Ghostscript 10.05.1 on Linux x86-64, AMD EPYC 9V74, in a shared
environment. The native harness linked against the installed libgs.so.10.
Each engine ran two independent rounds per document with 200 warmups and
100 timed conversions per round, in Java, GS, GS, Java order. Each table
entry pools 200 timed conversions. The final RGB error is normalized to
0–1 after compositing over white. Inputs came from corpus artifact 17894227006.

| EPS | Java median ms | GS median ms | Java p95 ms | GS p95 ms | RGB MAE |
| --- | ---: | ---: | ---: | ---: | ---: |
| dvips-typesetting | 12.674 | 5.281 | 15.097 | 6.328 | 0.017549 |
| gnuplot-lines | 3.651 | 3.389 | 4.544 | 10.181 | 0.010212 |
| graphviz-graph | 2.365 | 2.950 | 4.630 | 7.923 | 0.018947 |
| inkscape-shapes | 1.444 | 1.505 | 2.326 | 1.727 | 0.006884 |
| matplotlib-lines | 2.207 | 1.747 | 4.080 | 1.944 | 0.007958 |

Graphviz had a lower median on Java in both rounds. Inkscape was close
and the order changed between rounds. Java took about 2.4 times as long
for dvips. Some native p95 times were much higher than their medians.
See the [raw timings and input hashes](benchmarks/eps-paired-2026-12-26.json)
and the [binary digest](docs/RELEASE-NOTES.md#build-evidence).

Each implementation produced identical final images in its own two rounds.
The engines differ in rasterization, font handling and PNG output policy.
A latency difference does not establish equivalent output or statistical
superiority. Compare the [browser measurements](docs/RELEASE-NOTES.md)
separately. This run measures the release candidate as a whole. It does
not isolate any one optimization.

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

For dvips, measure parsing, execution, glyph construction, rasterization
and PNG separately. For raster-heavy jobs, track allocation, peak resident
memory, latency and output size. Check generated pixels and PostScript errors
on the same inputs before changing defaults.
