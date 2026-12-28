# Normal rendering with inspection disabled

[One Linux run](https://github.com/carstenartur/JavaPostScript/actions/runs/52250056953/job/161578995547)
on 2026-12-28 compared baseline `e1e9b6cd6e83faedde12261e736a8139eeaeffe1`
(A) and candidate `9e423041f8661ffbfb44eb9022f7aea0519ea662` (B).
The subsequent SpotBugs changes to inspection and picking were outside this run.

Each engine produced byte-identical SVG across revisions on all four
programs. The paired CPU intervals include 1 for every engine. The run
does not establish performance equivalence. In particular, the JVM
interval still admits about 9% extra CPU time. No observations were
discarded. The two Java revisions allocated virtually the same number
of bytes on the measured thread.

| Engine | Mean CPU A (µs/job) | Mean CPU B (µs/job) | Paired CPU change (95% interval) | Paired wall change (95% interval) |
| --- | ---: | ---: | ---: | ---: |
| Java 25 | 94.76 | 97.23 | +2.48% (−3.71%, +9.07%) | +1.57% (−2.22%, +5.51%) |
| TeaVM JS | 2319.53 | 2307.65 | −0.53% (−1.87%, +0.84%) | +0.36% (−0.94%, +1.68%) |
| TeaVM Wasm GC | 390.15 | 382.41 | −2.05% (−4.63%, +0.61%) | −2.81% (−15.21%, +11.41%) |

## Method and scope

The [harness](normal_svg.py) pins both processes to CPU 0 of one
Ubuntu 24.04 runner (AMD EPYC 9V74, Temurin 25.0.5.1, Node 24.22.3).
It uses [Java](NormalSvg.java) and [Node](normal-svg.mjs) drivers.
Each revision and engine received 640 warmup jobs and 1280 measured
jobs at a ceiling of 100000 interpreter units per job. The workload
is a repeated bound square, rotated curves, a clipped tile grid and a
long sine path. A batch contains 16 copies of each. Each of the 10
measured blocks contains four batches in alternating ABBA or BAAB
order. Within a block we average the two observations per revision,
then compute the geometric mean of the ten B/A ratios and a two-sided
Student interval on their logarithms. This differs from dividing the
two arithmetic means. The intervals reflect within-run variability,
not machine-to-machine variation. See the [reproduction commands](../demo/README.md#implementation-and-performance-checks).

The benchmark measures the normal renderer from each source build.
It excludes startup, the editor, optional instrumentation, browser
layout and interactive selection. The demo's normal worker continues
to use the unchanged pinned npm package. The browser test exercises
both engines in Chromium separately from this timing run.

## Original measurements

```text
java identical SVG, paired CPU ns/job (A,B) [(92794, 93013), (102865, 100541), (91141, 92566), (86384, 88831), (118772, 108968), (97227, 125117), (91420, 91261), (84517, 87789), (94265, 94528), (88200, 89730)]
  CPU us/job A=94.76 B=97.23 B/A=1.0248 95% CI [0.9629,1.0907]
  wall us/job A=199.21 B=203.23 B/A=1.0157 95% CI [0.9778,1.0551]
  allocated bytes/job A=140184.39 B=140184.34 B/A=1.0000 95% CI [1.0000,1.0000]
js identical SVG, paired CPU ns/job (A,B) [(2313906, 2349953), (2577227, 2599500), (2291758, 2279773), (2266648, 2271789), (2226805, 2229055), (2261773, 2278039), (2348156, 2237617), (2271023, 2283398), (2310586, 2259203), (2327375, 2288164)]
  CPU us/job A=2319.53 B=2307.65 B/A=0.9947 95% CI [0.9813,1.0084]
  wall us/job A=2516.06 B=2526.86 B/A=1.0036 95% CI [0.9906,1.0168]
wasm identical SVG, paired CPU ns/job (A,B) [(395938, 383211), (392242, 376656), (400453, 382148), (387867, 415273), (419109, 424164), (440023, 421656), (362773, 349812), (364398, 363047), (367836, 357805), (370844, 350344)]
  CPU us/job A=390.15 B=382.41 B/A=0.9795 95% CI [0.9537,1.0061]
  wall us/job A=456.94 B=445.75 B/A=0.9719 95% CI [0.8479,1.1141]
```
