# Optimized Ghostscript comparison

[Run 51820936589](https://github.com/carstenartur/JavaPostScript/actions/runs/51820936589), PR 158. JMH 15 measurements per case. Full EPS to PNG including file IO.

| Fixture | Java fresh ms | GS fresh ms | Java warm ms | Java median RSS KiB | GS median RSS KiB |
|---|---:|---:|---:|---:|---:|
| Gnuplot | 252.779 | 47.194 | 3.029 | 66620 | 30208 |
| Matplotlib | 159.576 | 42.362 | 1.639 | 60408 | 29392 |
| Graphviz | 230.820 | 65.865 | 1.975 | 66352 | 32664 |
| Inkscape | 147.363 | 41.855 | 1.069 | 59532 | 27860 |
| dvips | 327.070 | 42.401 | 11.208 | 78952 | 30168 |

Fresh Java remains 3.50–7.71x slower than fresh GS. Warm Java is not comparable to fresh GS as an engine-only benchmark. Historical fresh Java times decreased, but different runners prevent causal attribution. RSS medians from three fresh-process trials; warm RSS not measured. Raw JSON, fixture hashes and environment are available in the CI artifact. Next: persistent GS with equivalent document isolation and output semantics.
