# Second lexer comparison — 2026-12-25

[Successful run 51838254469](https://github.com/carstenartur/JavaPostScript/actions/runs/51838254469). Baseline e640fc6e774f7321ba029a6c1abdeae78f0575af; candidate 7954843764646a1bcf0051d8f19e99cc186604c9. Commit comparison lists only Lexer.java. Do not attribute results to parallel Interpreter or Type1 changes.

Same runner, identical EPS bytes, ABBA, two forks, three warmup and three measurement iterations per round. Candidate corpus gates passed. Streaming interpretation only, not PNG conversion.

## Time (µs/op)

| Fixture | A1 | B1 | B2 | A2 | Reduction of round means |
|---|---:|---:|---:|---:|---:|
| Gnuplot | 1758.095 | 1733.352 | 1751.240 | 1916.645 | 5.17% |
| Matplotlib | 342.008 | 380.588 | 345.981 | 339.144 | -6.67% |
| Graphviz | 549.945 | 523.900 | 514.698 | 529.275 | 3.76% |
| Inkscape | 127.860 | 123.854 | 124.498 | 126.374 | 2.31% |
| dvips | 13548.430 | 13061.903 | 12571.824 | 14022.861 | 7.03% |

## Allocation (B/op)

| Fixture | A1 | B1 | B2 | A2 | Reduction of round means |
|---|---:|---:|---:|---:|---:|
| Gnuplot | 1143100.586 | 1018007.369 | 1017335.137 | 1142423.176 | 10.95% |
| Matplotlib | 313210.156 | 295914.206 | 295594.481 | 312891.235 | 5.53% |
| Graphviz | 302965.110 | 278787.499 | 279492.327 | 302906.256 | 7.86% |
| Inkscape | 128200.902 | 115320.873 | 115320.876 | 128200.891 | 10.05% |
| dvips | 3387676.762 | 3084305.013 | 3084397.974 | 3376910.552 | 8.81% |

Allocation decreases consistently. Timing uncertainties are substantial, particularly dvips and Matplotlib; no statistically established speedup is claimed. Matplotlib mean time regresses. Retest with longer matched measurements before claiming a runtime improvement. Raw JSON and charts are available in the run artifact.
