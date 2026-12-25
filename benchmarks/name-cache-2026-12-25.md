# Name lookup cache: full versus selective invalidation

Full invalidation: [run 51840991091](https://github.com/carstenartur/JavaPostScript/actions/runs/51840991091), revision 4429b5e70adfe3348d988ac0d349a9276caf738d. Selective invalidation: [run 51841441548](https://github.com/carstenartur/JavaPostScript/actions/runs/51841441548), revision 2bf0ef5d7e38cd5f5578c8c4160939bf6b965902.

| Fixture | Full hits | Full misses | Selective hits | Selective misses |
|---|---:|---:|---:|---:|
| Gnuplot | 1915 | 2347 | 3995 | 267 |
| Matplotlib | 353 | 383 | 441 | 295 |
| Graphviz | 205 | 394 | 408 | 191 |
| Inkscape | 67 | 181 | 164 | 84 |
| dvips | 27573 | 3293 | 29663 | 1203 |

Both runs passed byte-identical PNG comparisons with cache disabled and enabled for all five fixtures. No capacity misses. Total lookup counts match per fixture. Invalidation counters have different semantics and are not directly comparable. Hit rates are not timing measurements. The opt-in warm PNG ABBA comparison is [run 51841585857](https://github.com/carstenartur/JavaPostScript/actions/runs/51841585857); completed successfully. Keep cache disabled by default until performance and semantic evidence are reviewed.

## Warm PNG ABBA results (µs/op)

| Fixture | Off 1 | On 1 | On 2 | Off 2 |
|---|---:|---:|---:|---:|
| Gnuplot | 3016.969 | 2975.600 | 2973.570 | 2960.757 |
| Matplotlib | 1643.083 | 1680.049 | 1663.649 | 1641.627 |
| Graphviz | 1940.636 | 1937.050 | 1930.135 | 1932.495 |
| Inkscape | 1083.875 | 1116.571 | 1082.792 | 1123.933 |
| dvips | 10516.817 | 10429.202 | 10174.666 | 10485.216 |

All timing differences are within reported uncertainty. Allocation means increased on every fixture. Do not enable this cache by default; retain as experimental evidence. Investigate cheaper instruction-local lookup guards separately.
