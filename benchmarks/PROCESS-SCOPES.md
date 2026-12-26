# Benchmark scopes

| Question | Comparison | Evidence |
| --- | --- | --- |
| How long does a document take in a running service? | Warm JVM and initialized libgs with per-document reset, EPS input, rasterization, PNG and output I/O | [Local protocol](../BENCHMARKS.md#local-eps-comparison) |
| What if a Java application shells out for each document? | Warm Java and a fresh Ghostscript process | [Integration comparison](ghostscript-recomparison-2026-12-25.md) |
| How long does a one-off command take? | Fresh JVM and fresh Ghostscript | [Process comparison](ghostscript-process-2026-12-25.md) |

Keep the three scopes separate. Report dimensions, quality differences,
sampling, host, CPU, memory and engine versions. Compare throughput,
latency, allocation and resident memory independently when measured.
