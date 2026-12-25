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

## Live heap before and after releasing page

[Run 51846691705](https://github.com/carstenartur/JavaPostScript/actions/runs/51846691705), revision 34241bede4f1cf294c8db952a206de0c27fd052b.

| Mode | Live bytes with page | Live bytes after release | Difference | Object count difference |
|---|---:|---:|---:|---:|
| Object | 9473944 | 3616744 | 5857200 | 224727 |
| Packed | 6050688 | 3603248 | 2447440 | 3122 |

Estimated page-associated live heap decreases 58.22%; object count difference decreases 98.61%. Single JVM per mode, histogram difference rather than dominator retained size; unrelated runtime changes may contribute. Dense fixture only. Peak RSS remains unchanged and runtime gain not established. This supports retaining packed paths as an optional memory-oriented representation, not a universal speed claim.
