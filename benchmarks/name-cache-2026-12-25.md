# Name lookup cache: full versus selective invalidation

Full invalidation: [run 51840991091](https://github.com/carstenartur/JavaPostScript/actions/runs/51840991091), revision 4429b5e70adfe3348d988ac0d349a9276caf738d. Selective invalidation: [run 51841441548](https://github.com/carstenartur/JavaPostScript/actions/runs/51841441548), revision 2bf0ef5d7e38cd5f5578c8c4160939bf6b965902.

| Fixture | Full hits | Full misses | Selective hits | Selective misses |
|---|---:|---:|---:|---:|
| Gnuplot | 1915 | 2347 | 3995 | 267 |
| Matplotlib | 353 | 383 | 441 | 295 |
| Graphviz | 205 | 394 | 408 | 191 |
| Inkscape | 67 | 181 | 164 | 84 |
| dvips | 27573 | 3293 | 29663 | 1203 |

Both runs passed byte-identical PNG comparisons with cache disabled and enabled for all five fixtures. No capacity misses. Total lookup counts match per fixture. Invalidation counters have different semantics and are not directly comparable. Hit rates are not timing measurements. The opt-in warm PNG ABBA comparison is [run 51841585857](https://github.com/carstenartur/JavaPostScript/actions/runs/51841585857); results pending. Keep cache disabled by default until performance and semantic evidence are reviewed.
