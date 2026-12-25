# Corrected packed path retention

[Run 51846097780](https://github.com/carstenartur/JavaPostScript/actions/runs/51846097780), revision b466c57605e4dead174b81c2d3b4f71b9d817667. Drawing now preserves PackedPath instead of List.copyOf rematerialization.

Dense fixture: object mode histogram contains 111884 Point objects (3580288 bytes), 110127 Line objects (1762032 bytes), 535 Drawing objects. Packed mode contains 535 PackedPath objects (17120 bytes) and 535 Drawing objects; Point and Line absent from printed top 37. Primitive arrays increase; whole JVM histogram is not exclusive retained page size.

Warm PNG JFR measurement: off 74828.555 ± 9615.575 µs/op, on 73149.125 ± 9276.020 µs/op. Allocation off 72991803.597 B/op, on 72653947.995 B/op. One fork per mode, sequential profiling, not an ABBA timing proof. Corrected representation warrants further retained memory and exact image checks. No default activation yet.
