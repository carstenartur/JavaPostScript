# Primitive stack comparison, 2026-12-25

[CI evidence](https://github.com/carstenartur/JavaPostScript/actions/runs/51769370612).
Baseline 189d40d377173cb91f8e115958549133202934e2; candidate 32e031c96f8a56a4bda692d343fdee596f8c016e.
Same hosted runner, ABBA order, two forks per round, three 500 ms warmups and four 500 ms measurements. Values below are arithmetic means of round scores transcribed from job logs, not pooled confidence intervals.

| Benchmark | Iterations | Baseline us/op | Candidate us/op | Baseline B/op | Candidate B/op |
|---|---:|---:|---:|---:|---:|
| executeNumeric | 100 | 2.636 | 2.350 | 9864 | 7872 |
| executeNumeric | 1000 | 25.453 | 22.291 | 89091 | 65485 |
| executeNumeric | 10000 | 264.367 | 219.758 | 881074 | 641477 |
| endToEndNumeric | 100 | 6.630 | 6.471 | 38088 | 36072 |
| endToEndNumeric | 1000 | 29.469 | 26.374 | 117309 | 93672 |
| endToEndNumeric | 10000 | 272.429 | 226.631 | 909299 | 669678 |
| interpretGraphics | 100 | 2.189 | 1.916 | 7896 | 8232 |
| interpretGraphics | 1000 | 22.356 | 21.278 | 103952 | 104288 |
| interpretGraphics | 10000 | 223.686 | 217.191 | 1049899 | 1050235 |

Numeric allocation reductions are consistent across both rounds. Graphics allocation increases by about 336 B/op; smaller graphics timing differences may be noise. The 10000-iteration numeric baseline has substantial timing uncertainty. No external interpreter comparison, peak RSS measurement or real EPS corpus is included. Raw JSON and environment are available as workflow artifacts subject to retention. Repeat on dedicated hardware before making broad performance claims.
