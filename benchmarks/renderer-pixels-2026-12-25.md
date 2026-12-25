# Renderer exact pixel comparison

[Successful run 51821080196](https://github.com/carstenartur/JavaPostScript/actions/runs/51821080196).
Baseline 76ed566808898f67f787404d81362eb37d737b57; candidate a988d92afe54ba459b81c3ea90303055dc529503.

Identical EPS input bytes and same runner; decoded RGBA pixels compared exactly.

| Fixture | Width | Height | Different pixels |
|---|---:|---:|---:|
| dvips | 202 | 75 | 0 |
| Gnuplot | 216 | 144 | 0 |
| Graphviz | 154 | 188 | 0 |
| Inkscape | 174 | 114 | 0 |
| Matplotlib | 216 | 144 | 0 |

Total 126070 pixels, zero differences. This establishes equality for these fixtures only, not universal rendering equivalence or PostScript conformance. Performance measurements are separate. Both image sets and input hashes are retained in the CI artifact subject to retention.
