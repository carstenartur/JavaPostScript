# Local file-streaming validation (2026-12-25)

Baseline: PR #195 head `61fd9b357bd0231b0a52d24dbc2671fb04293778`.
Candidate: file-based input window, raster ownership transfer and PNG file-backed output.
One fresh JVM per row, same Linux executor, Temurin 25.0.5, `-Xmx1g`, same
50,181,331-byte deterministic 3840x2160 RGB fixture from `corpus/generate-raster.py`.
Input limit 60,000,000; step limit 150,000,000; sample limit 25,000,000; image
pixel limit 9,000,000. Linux child peak RSS from `wait4`, wall time using a
monotonic clock. No remote JMH or CI measurement initiated for this experiment.

| Version / profile | wall s (single observation) | peak RSS KiB | PNG bytes |
|---|---:|---:|---:|
| Baseline DEFAULT | 1.453 | 323004 | 13625366 |
| Candidate DEFAULT | 1.067 | 158352 | 13625366 |
| Candidate FAST | 1.034 | 152064 | 14193404 |

Every decoded RGB pixel of all three outputs matched local Ghostscript 10.05.1
(`png16m`, 72 dpi, EPS crop). DEFAULT candidate PNG size is unchanged. The
observed DEFAULT peak RSS reduction is 51.0%; wall observations are descriptive,
not a statistically controlled speed claim. In particular, Ghostscript's PNG
size differs dramatically (78,645 bytes), so do not equate compression workloads.
Tests use synthetic data, not photographic or arbitrary PostScript workloads.
The timing schema changed: metadata now includes the first file scan, and the
interpretation phase includes the second streaming file read. Do not mix those
buckets with historical read/DSC/interpretation measurements.

Additional local reference checks, with existing per-document RGB error limits:

| Generated EPS | Mean absolute normalized RGB error | Existing maximum |
|---|---:|---:|
| Matplotlib | 0.007958 | 0.010 |
| Graphviz | 0.018966 | 0.025 |
| Inkscape | 0.006884 | 0.010 |

All three generated outputs met the existing limits. Gnuplot is not installed
in this executor, and the LaTeX installation lacks the `latex` format, so the
complete five-generator corpus was not run locally. Numeric and error differential
suites passed (including 10,000 combined cases); a new Ghostscript-encode/Java-decode
LZW differential test covers width transitions and EarlyChange 0 and 1.
