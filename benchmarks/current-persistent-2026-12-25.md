# Current initialized Ghostscript comparison

[Run 51848607568](https://github.com/carstenartur/JavaPostScript/actions/runs/51848607568), revision 8baf2ec84a638fedd34c3d7397a94639717be7e5. All 1000 native output comparisons passed. Warm Java JMH and persistent libgs, same runner, different sampling protocols.

| Fixture | Java mean ms | JMH error ms | GS mean ms | GS median ms | GS p95 ms |
|---|---:|---:|---:|---:|---:|
| Gnuplot | 2.343671 | 0.049630 | 2.434174 | 2.356835 | 2.815766 |
| Matplotlib | 1.231693 | 0.044711 | 1.262542 | 1.232017 | 1.380307 |
| Graphviz | 1.448424 | 0.037484 | 2.064066 | 2.023310 | 2.281684 |
| Inkscape | 0.759791 | 0.053083 | 1.079885 | 1.065279 | 1.154592 |
| dvips | 8.735188 | 0.502750 | 3.747744 | 3.718809 | 3.910669 |

Four lower Java means, but small differences are not proof of superiority. dvips remains slower. Native reference pixel checks do not imply Java exact equality. No cross-run hardware-normalized improvement claim.
