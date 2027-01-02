# JavaPostScript · Warm JVM

[Base c7fe0df5a](https://github.com/carstenartur/JavaPostScript/commit/c7fe0df5a0b14c889fa34b9e8d93c2372012ca51) → [candidate 9feabbe64](https://github.com/carstenartur/JavaPostScript/commit/9feabbe64413ea53c078108114462b145e30a901)

Four paired forks per case · Java 25 · one thread · FAST PNG · 72 dpi

| Workload | Base µs/op | Candidate µs/op | Δ time | Candidate ops/s | Base B/op | Candidate B/op | Δ allocation | Signal |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| compileNumeric | 0.55 | 0.57 | +2.6% | 1,758,346.4 | 1,984 | 1,984 | +0.0% | — |
| executeNumeric | 56.77 | 56.77 | -0.2% | 17,613.4 | 48,193 | 48,193 | -0.0% | — |
| uncachedGlyphs | 111.77 | 113.26 | +1.5% | 8,829.2 | 816,002 | 816,002 | +0.0% | — |
| renderSvg | 52.23 | 52.36 | +0.4% | 19,097.1 | 44,457 | 44,457 | +0.0% | — |
| renderRaster | 37.72 | 37.43 | -0.9% | 26,717.6 | 84,017 | 84,017 | +0.0% | — |
| raster-operators.eps | 84.74 | 84.91 | +0.3% | 11,777.2 | 167,178 | 167,209 | +0.0% | — |
| ruler.eps | 95.04 | 94.76 | +0.1% | 10,553.2 | 183,591 | 183,645 | +0.0% | — |

**0 advisory signals**. A dash means insufficient evidence for a warning.

Absolute values are medians. Deltas are medians of paired changes. Positive values mean more time or allocation.
Throughput is the reciprocal of single-thread latency. B/op measures allocation, not peak memory.

[Method and thresholds](https://github.com/carstenartur/JavaPostScript/blob/9feabbe64413ea53c078108114462b145e30a901/benchmarks/performance/README.md)
 · [Run and raw measurements](https://github.com/carstenartur/JavaPostScript/actions/runs/53312398019)

## Recent main changes

Time change against each push's own base. Different runners make absolute times across rows unreliable.

| Commit | compileNumeric | executeNumeric | uncachedGlyphs | renderSvg | renderRaster | raster-operators.eps | ruler.eps |
|---|---:|---:|---:|---:|---:|---:|---:|
| [9feabbe64](https://github.com/carstenartur/JavaPostScript/commit/9feabbe64413ea53c078108114462b145e30a901) | +2.6% | -0.2% | +1.5% | +0.4% | -0.9% | +0.3% | +0.1% |
| [c7fe0df5a](https://github.com/carstenartur/JavaPostScript/commit/c7fe0df5a0b14c889fa34b9e8d93c2372012ca51) | -1.3% | -0.6% | +0.4% | +0.2% | +0.2% | +1.1% | +3.1% |
