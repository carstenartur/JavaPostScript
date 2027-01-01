# JavaPostScript · Warm JVM

[Base 743899421](https://github.com/carstenartur/JavaPostScript/commit/743899421c8e7a7b89a152e90e5f5e7c296602bf) → [candidate c7fe0df5a](https://github.com/carstenartur/JavaPostScript/commit/c7fe0df5a0b14c889fa34b9e8d93c2372012ca51)

Four paired forks per case · Java 25 · one thread · FAST PNG · 72 dpi

| Workload | Base µs/op | Candidate µs/op | Δ time | Candidate ops/s | Base B/op | Candidate B/op | Δ allocation | Signal |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| compileNumeric | 0.59 | 0.58 | -1.3% | 1,725,656.3 | 1,984 | 1,984 | -0.0% | — |
| executeNumeric | 70.75 | 70.15 | -0.6% | 14,254.3 | 48,193 | 48,169 | -0.0% | — |
| uncachedGlyphs | 109.63 | 109.10 | +0.4% | 9,166.1 | 816,002 | 816,002 | +0.0% | — |
| renderSvg | 63.47 | 63.48 | +0.2% | 15,752.1 | 44,457 | 44,457 | +0.0% | — |
| renderRaster | 26.13 | 26.26 | +0.2% | 38,083.5 | 84,016 | 84,024 | +0.0% | — |
| raster-operators.eps | 134.85 | 136.40 | +1.1% | 7,331.6 | 167,382 | 167,439 | +0.1% | — |
| ruler.eps | 155.78 | 159.99 | +3.1% | 6,250.2 | 183,737 | 183,840 | +0.1% | — |

**0 advisory signals**. A dash means insufficient evidence for a warning.

Absolute values are medians. Deltas are medians of paired changes. Positive values mean more time or allocation.
Throughput is the reciprocal of single-thread latency. B/op measures allocation, not peak memory.

[Method and thresholds](https://github.com/carstenartur/JavaPostScript/blob/c7fe0df5a0b14c889fa34b9e8d93c2372012ca51/benchmarks/performance/README.md)
 · [Run and raw measurements](https://github.com/carstenartur/JavaPostScript/actions/runs/53198402737)

## Recent main changes

Time change against each push's own base. Different runners make absolute times across rows unreliable.

| Commit | compileNumeric | executeNumeric | uncachedGlyphs | renderSvg | renderRaster | raster-operators.eps | ruler.eps |
|---|---:|---:|---:|---:|---:|---:|---:|
| [c7fe0df5a](https://github.com/carstenartur/JavaPostScript/commit/c7fe0df5a0b14c889fa34b9e8d93c2372012ca51) | -1.3% | -0.6% | +0.4% | +0.2% | +0.2% | +1.1% | +3.1% |
