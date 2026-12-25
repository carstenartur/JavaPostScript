# High resolution raster performance

[Run 51853886999](https://github.com/carstenartur/JavaPostScript/actions/runs/51853886999), revision b7cb472167f8c6443440990092c6f65ee9c055c1.

| Fixture | Interpret us | Raster us | End-to-end us | Java median RSS KiB | GS median RSS KiB |
|---|---:|---:|---:|---:|---:|
| 1280x720 | 10073.147 | 2380.592 | 12494.144 | 88356 | 30316 |
| 1920x1080 | 21152.397 | 5106.435 | 26782.888 | 126056 | 33776 |
| 3840x2160 | 79296.576 | 20870.716 | 101941.085 | 324528 | 32312 |

JMH excludes startup and PNG encoding; RSS includes cold processes and PNG output. Three RSS trials per engine. No direct warmed Ghostscript timing comparison yet. Java RSS scales strongly with image size, unlike GS in this experiment. Prioritize input streaming and avoiding decoded raster copies.
