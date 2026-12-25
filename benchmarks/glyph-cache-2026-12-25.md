# Native Type 1 glyph cache — 2026-12-25

[CI run 51811983165](https://github.com/carstenartur/JavaPostScript/actions/runs/51811983165), commit 1bdc03c090d1e0b0d741edfc02b258fbdc93618e.

Java 25, same runner, JMH 1.37, 3 forks, 5 warmup and 5 measurement iterations of 1 second, GC profiler. Identical synthetic glyph, warm cache versus disabled cache. Outline equality checked in setup.

| Lookups | Cached us/op | Uncached us/op | Speedup | Cached B/op | Uncached B/op |
|---:|---:|---:|---:|---:|---:|
| 100 | 0.818 | 11.784 | 14.40 | 0.01 | 113600.08 |
| 1000 | 8.782 | 116.779 | 13.30 | 0.06 | 1136000.82 |
| 10000 | 79.467 | 1157.989 | 14.57 | 0.56 | 11360008.16 |

These are mean scores from the workflow summary, not confidence intervals. The raw JMH JSON and environment are retained in the run artifact subject to GitHub retention. Cache construction and first lookup are excluded. This does not establish a whole-document speedup or a comparison with Ghostscript.
