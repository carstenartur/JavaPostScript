# PNG compression follow-up

[Document run 51858224223](https://github.com/carstenartur/JavaPostScript/actions/runs/51858224223) and [content run 51857800645](https://github.com/carstenartur/JavaPostScript/actions/runs/51857800645). All pixel checks passed.

| Fixture | Default ms | 0.75 ms | 0.9 ms | Default bytes | 0.75 bytes | 0.9 bytes |
|---|---:|---:|---:|---:|---:|---:|
| HD | 135.960 | 114.431 | 109.577 | 1955451 | 1982161 | 1988855 |
| UHD | 961.233 | 858.214 | 822.243 | 13625366 | 14216694 | 14193404 |
| Gnuplot | 4.568 | 4.247 | 4.504 | 4502 | 5283 | 5358 |

UHD isolated encoding default vs 0.9: gradient 658.467 vs 499.976 ms; noise 1691.396 vs 1222.591 ms; vector 314.018 vs 180.246 ms. Candidate 0.9 for raster-heavy documents; retain default for vector documents until stronger evidence. Gnuplot timing uncertainty overlaps and size grows 19%. Synthetic content only; photographic validation pending. Different output stream APIs in document benchmark may contribute to measured differences. No cross-run Ghostscript superiority claim.
