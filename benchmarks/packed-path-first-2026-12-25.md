# Initial packed path comparison

[Run 51844193707](https://github.com/carstenartur/JavaPostScript/actions/runs/51844193707), revision 4e50c0f2ce102ffe4603069a9d16f72c40579954. All five PNG outputs byte-identical. ABBA, two forks, three warmup and three measurement iterations. Warm PNG conversion.

| Fixture | Off 1 µs | On 1 µs | On 2 µs | Off 2 µs | Off mean B/op | On mean B/op |
|---|---:|---:|---:|---:|---:|---:|
| Gnuplot | 2385.529 | 2326.177 | 2383.913 | 2341.583 | 1473892 | 1477404 |
| Matplotlib | 1256.395 | 1227.101 | 1230.244 | 1205.641 | 519473 | 519461 |
| Graphviz | 1561.444 | 1554.799 | 1513.447 | 1510.602 | 589347 | 589868 |
| Inkscape | 794.112 | 841.475 | 800.584 | 786.751 | 258186 | 258602 |
| dvips | 8630.798 | 8527.800 | 8308.375 | 8598.758 | 3237714 | 3248545 |

Timing differences within reported uncertainty; no meaningful allocation reduction established. Current snapshot packing still constructs original segment objects. Retained memory on dense vector fixtures and direct primitive builder integration remain to be tested. Keep disabled by default.
