# EPS conversion on one Linux CPU

## Measured results with font mapping

In the [PR 242 measurement](https://github.com/carstenartur/JavaPostScript/actions/runs/52279350280/job/161675475425)
all 30 inputs passed for WasmTex and both JavaPostScript builds. The
geometric mean of the per-file warmed median CPU time ratios was 4.96%
for JavaPostScript relative to WasmTex. Peak process RSS was 98.05 MiB
and 95.1 MiB respectively. The two JavaPostScript builds had the same
Nimbus Sans font. WasmTex used its own font handling. These figures
apply to the measured EPS workload and include changes beyond fonts.
See the [comparison and control results](https://github.com/carstenartur/JavaPostScript/pull/242).

## Historical baseline without a font mapping

[PR 240, measurement job](https://github.com/carstenartur/JavaPostScript/actions/runs/52271237204/job/161648534932)
ran on 28 December 2026 on the proposed merge tree
`c91127e59cb3016589694f88bae1440046d33501` at head
`37d3b8cd2f21087ff463ae25ca7ef39b707f6031`. The timing step passed.
A separate regression check in the same job detected missing Helvetica
in the two portable renderers. The figures below describe that initial
tree and exclude the later font mapping.

### Baseline findings

JavaPostScript used 5.82% of WasmTex's CPU time by geometric mean of the
29 per-file median ratios. The maximum measured process RSS on the paired
set was about 38% higher. WasmTex passed the fidelity screen on all 30
inputs. JavaPostScript passed on 29. Both received the original input bytes
with no additional font mapping. No time from the failed conversion counts
towards the result.

| Set | Inputs | WasmTex pass | JavaPostScript pass | Pairs | CPU B/A |
|---|---:|---:|---:|---:|---:|
| cassandra | 18 | 18 | 18 | 18 | 0.1025 |
| science | 2 | 2 | 2 | 2 | 0.2605 |
| visicut | 10 | 10 | 9 | 9 | 0.0134 |
| All | 30 | 30 | 29 | 29 | 0.0582 |

Matched cases only. CPU and elapsed times are medians of file medians.
RSS includes the Node process. Output is the median of per-file median PDF sizes.

| Engine | CPU µs | Elapsed µs | Max RSS MiB | PDF bytes |
|---|---:|---:|---:|---:|
| WasmTex | 41897.5 | 42965.7 | 97.3 | 1222 |
| JavaPostScript | 2688.0 | 3720.4 | 133.9 | 1580 |

Only this mix of small figures and these two public EPS-to-PDF entry points
were measured. WasmTex CPU times cluster near 40–45 ms even for short
inputs. The experiment cannot separate fixed per-call work from interpreter
cost. The 18 related brand assets are correlated. The two scientific
plots represent a different workload with a smaller performance gap.

## Output quality

For ten colored Cassandra variants, JavaPostScript's normalized ink
error ranged from 0.103 to 0.244 against Ghostscript. WasmTex was closer
to the reference. Both engines have matching reported errors on the
scientific figures. The alpha and ink thresholds were 0.18 and 0.35.
Passing this test does not guarantee color equivalence. The VisiCutR
text document uses an unembedded Helvetica font. The package now accepts
a caller-selected replacement for each conversion.

## Run details

Linux x86-64, Node 24.22.3, Ghostscript 10.02.1 at 144 dpi. Each engine
ran with affinity to CPU 0, four seconds total process CPU time per input,
a 256 MiB V8 old-space cap and a monitored 512 MiB RSS limit. Four warmups
and eight timed samples per input used the [documented order](README.md).
The [input manifest](../../integration/eps/cases.json) pins the original files.

- WasmTex EPS converter 0.1.0 archive SHA-256 `29a859720813614a0c89c61495fb57b7fc22233131669a98d2e1009e1df602ce`
- JavaPostScript Wasm GC module SHA-256 `bde92dd221ee84b45a82cc9d2bba4b9f7a1abc24bd2d372906f9beaa8a8ddd0f`

## Individual results

Each cell gives the median CPU time and the maximum alpha and ink errors
across distinct measured PDFs. Errors are rounded to three decimal places.

| File | WasmTex | JavaPostScript |
|---|---|---|
| cassandra/cassandra-compact-black.eps | pass 41909.5 µs (0.000, 0.000) | pass 4762.5 µs (0.000, 0.000) |
| cassandra/cassandra-compact-on-dark.eps | pass 42136.0 µs (0.000, 0.000) | pass 5116.0 µs (0.000, 0.244) |
| cassandra/cassandra-compact-on-light.eps | pass 42209.5 µs (0.000, 0.000) | pass 5043.5 µs (0.000, 0.223) |
| cassandra/cassandra-compact-white.eps | pass 42083.0 µs (0.000, 0.000) | pass 4927.5 µs (0.000, 0.000) |
| cassandra/cassandra-horizontal-black.eps | pass 43103.5 µs (0.000, 0.000) | pass 7531.5 µs (0.000, 0.000) |
| cassandra/cassandra-horizontal-on-dark.eps | pass 43056.5 µs (0.000, 0.000) | pass 5775.0 µs (0.000, 0.229) |
| cassandra/cassandra-horizontal-on-light.eps | pass 42844.0 µs (0.000, 0.000) | pass 7564.5 µs (0.000, 0.223) |
| cassandra/cassandra-horizontal-white.eps | pass 42973.5 µs (0.000, 0.000) | pass 6600.0 µs (0.000, 0.000) |
| cassandra/cassandra-mark-black.eps | pass 41617.0 µs (0.000, 0.000) | pass 2688.0 µs (0.000, 0.000) |
| cassandra/cassandra-mark-on-dark.eps | pass 41833.0 µs (0.000, 0.000) | pass 2577.5 µs (0.000, 0.231) |
| cassandra/cassandra-mark-on-light.eps | pass 41897.5 µs (0.000, 0.000) | pass 2171.5 µs (0.000, 0.223) |
| cassandra/cassandra-mark-red-figure-on-dark.eps | pass 41518.0 µs (0.000, 0.000) | pass 1899.0 µs (0.000, 0.235) |
| cassandra/cassandra-mark-red-figure-on-light.eps | pass 41501.0 µs (0.000, 0.000) | pass 2675.0 µs (0.000, 0.103) |
| cassandra/cassandra-mark-white.eps | pass 41543.0 µs (0.000, 0.000) | pass 1638.5 µs (0.000, 0.000) |
| cassandra/cassandra-stacked-black.eps | pass 43036.5 µs (0.000, 0.000) | pass 7427.5 µs (0.000, 0.000) |
| cassandra/cassandra-stacked-on-dark.eps | pass 43035.0 µs (0.000, 0.000) | pass 6298.5 µs (0.000, 0.229) |
| cassandra/cassandra-stacked-on-light.eps | pass 43081.0 µs (0.000, 0.000) | pass 7650.5 µs (0.000, 0.223) |
| cassandra/cassandra-stacked-white.eps | pass 43288.0 µs (0.000, 0.000) | pass 5116.0 µs (0.000, 0.000) |
| science/type3.eps | pass 43285.5 µs (0.000, 0.093) | pass 12008.0 µs (0.000, 0.093) |
| science/type42.eps | pass 44656.0 µs (0.000, 0.137) | pass 10927.5 µs (0.000, 0.137) |
| visicut/import_eps_bbox_offset.eps | pass 40388.5 µs (0.000, 0.000) | pass 463.5 µs (0.000, 0.000) |
| visicut/import_eps_curves.eps | pass 40459.5 µs (0.000, 0.000) | pass 555.0 µs (0.000, 0.000) |
| visicut/import_eps_dash.eps | pass 40459.5 µs (0.000, 0.000) | pass 512.5 µs (0.000, 0.000) |
| visicut/import_eps_fill_only.eps | pass 40579.5 µs (0.000, 0.000) | pass 493.5 µs (0.000, 0.000) |
| visicut/import_eps_hires_bbox.eps | pass 40464.5 µs (0.000, 0.000) | pass 541.0 µs (0.000, 0.000) |
| visicut/import_eps_lines.eps | pass 40420.0 µs (0.000, 0.000) | pass 537.5 µs (0.000, 0.000) |
| visicut/import_eps_linewidth_zero.eps | pass 40502.0 µs (0.000, 0.000) | pass 520.5 µs (0.000, 0.000) |
| visicut/import_eps_procedure_loop.eps | pass 40384.0 µs (0.000, 0.000) | pass 706.5 µs (0.000, 0.000) |
| visicut/import_eps_text.eps | pass 43804.5 µs (0.000, 0.000) | ERROR unsupported font metrics: Helvetica [operator show] [source offset 124, token NAME] |
| visicut/import_eps_transform.eps | pass 40368.5 µs (0.000, 0.000) | pass 599.0 µs (0.000, 0.000) |
