# Dense vector scaling — 2026-12-25

[Successful run 51843181696](https://github.com/carstenartur/JavaPostScript/actions/runs/51843181696), revision ee584811a51e84ece4901dd8d9db23a4814b5a40.

| Samples per curve | EPS bytes | Java peak KiB | GS peak KiB | RGB MAE |
|---:|---:|---:|---:|---:|
| 200 | 30250 | 71816 | 30740 | 0.01511719 |
| 2000 | 68178 | 76244 | 30776 | 0.01515946 |
| 10000 | 217439 | 83144 | 30840 | 0.01524845 |
| 20000 | 375330 | 101060 | 30740 | 0.01535435 |
| 100000 | 739407 | 131104 | 30820 | 0.01398135 |

All ten conversions exited successfully. Three curves per fixture, fixed 432x288 viewport. Sample counts are generator inputs, not emitted segment counts: Gnuplot may simplify geometry. White-composited RGB MAE. Single cold process peak RSS per engine and fixture includes startup; not a warmed library memory benchmark. No resource limits changed. Larger Java RSS motivates investigation of retained input, token and graphics model storage; these measurements alone do not identify causality.
