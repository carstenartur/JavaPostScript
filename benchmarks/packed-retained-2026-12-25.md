# Corrected packed path retention

[Run 51846097780](https://github.com/carstenartur/JavaPostScript/actions/runs/51846097780), revision b466c57605e4dead174b81c2d3b4f71b9d817667. Drawing now preserves PackedPath instead of List.copyOf rematerialization.

Dense fixture: object mode histogram contains 111884 Point objects (3580288 bytes), 110127 Line objects (1762032 bytes), 535 Drawing objects. Packed mode contains 535 PackedPath objects (17120 bytes) and 535 Drawing objects; Point and Line absent from printed top 37. Primitive arrays increase; whole JVM histogram is not exclusive retained page size.

Warm PNG JFR measurement: off 74828.555 ± 9615.575 µs/op, on 73149.125 ± 9276.020 µs/op. Allocation off 72991803.597 B/op, on 72653947.995 B/op. One fork per mode, sequential profiling, not an ABBA timing proof. Corrected representation warrants further retained memory and exact image checks. No default activation yet.

## Corrected five-document ABBA

[Run 51846097805](https://github.com/carstenartur/JavaPostScript/actions/runs/51846097805). All five PNG files identical. Mean of two rounds per mode:

| Fixture | Off µs | On µs | Off B/op | On B/op |
|---|---:|---:|---:|---:|
| Gnuplot | 3395.265 | 3334.996 | 1475416 | 1463341 |
| Matplotlib | 1813.861 | 1817.381 | 519576 | 521271 |
| Graphviz | 2263.864 | 2210.766 | 590705 | 581476 |
| Inkscape | 1142.551 | 1172.308 | 258289 | 258966 |
| dvips | 12040.434 | 11767.329 | 3255376 | 3234935 |

Timing uncertainties overlap; no established runtime gain. Allocation differences small. [Corrected scaling run 51846524802](https://github.com/carstenartur/JavaPostScript/actions/runs/51846524802) also passed all PNG comparisons, but peak RSS remains effectively unchanged. Await isolated model heap estimate before deciding adoption.
