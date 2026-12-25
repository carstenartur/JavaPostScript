# Ghostscript process baseline — 2026-12-25

[CI run 51813561661](https://github.com/carstenartur/JavaPostScript/actions/runs/51813561661), commit 69bf31390218925188bfea490a05dfe0889052f8.

Fresh process per EPS-to-PNG conversion, identical input files, 72 dpi, same runner. JMH 3 forks, 5 warmup and 5 measurement iterations of 1 second. Mean and reported JMH error in microseconds.

| Document | Java mean | Java error | GS mean | GS error |
|---|---:|---:|---:|---:|
| Gnuplot | 425408.044 | 8294.402 | 56080.570 | 3621.121 |
| Matplotlib | 255031.180 | 4116.349 | 49064.300 | 340.330 |
| Graphviz | 342827.420 | 3686.880 | 82058.020 | 10782.587 |
| Inkscape | 200497.735 | 2443.894 | 47452.629 | 263.872 |
| dvips | 555131.163 | 15278.051 | 48633.268 | 307.279 |

Peak RSS in KiB, three separate trials per engine:

| Document | Java trials | GS trials |
|---|---|---|
| Gnuplot | 76904,76336,77264 | 30056,30492,30152 |
| Matplotlib | 64848,64808,64444 | 29156,29080,29304 |
| Graphviz | 69452,69100,69312 | 32708,32840,32920 |
| Inkscape | 57604,60764,60592 | 27912,27752,28112 |
| dvips | 100836,102796,100516 | 30032,29944,30212 |

Ghostscript wins every fresh-process case. This does not isolate JVM startup, rendering or PNG encoding, and does not establish warm server throughput. Antialiasing and PNG compression differ. Raw JSON, environment and fixture hashes are in the CI artifact subject to retention.
