# Warm JMH dashboard

[Latest main measurements and history](https://github.com/carstenartur/JavaPostScript/tree/performance-data) ·
[PR summaries and raw results](https://github.com/carstenartur/JavaPostScript/actions/workflows/performance.yml)

Open **Warm JMH → compare** for a PR. The job summary compares the exact
main base and proposed head from the event. An annotation names each
affected workload and metric. Warnings are advisory. A failed build, missing
case, duplicate, invalid score or unexpected unit fails the comparison.

On a main push, the same suite compares the previous and new main commits.
Only a main publication job can update the data branch. It keeps the last
12 published comparisons in view and earlier snapshots in Git. Each run
retains JSON and host details for 30 days. Read the two SHAs before using a
snapshot. Superseded main runs may skip publication.

## Reading the numbers

Each checkout uses the candidate's JMH sources and input files. Four
adjacent pairs run on one runner in AB, BA, BA, AB order (A is the base).
Each case gets a fresh fork per side per pair, one thread, 384 MiB heap,
four 500 ms warmups and five 400 ms measurements. JMH averages the timed
iterations. The table shows median fork scores and the median of the four
relative changes, which can differ from the ratio of the two medians.

| Metric | Advisory threshold in at least three of four pairs |
|---|---|
| Time per operation | Increase over 5% |
| Allocation per operation | Increase over 10% and at least 64 B/op |
| Operations per second | Derived from median time, no duplicate warning |

A new allocation from zero uses the absolute floor. This is a screening
rule, not a significance test. Check raw forks, JIT warmup, GC and host
load before attributing a change. A positive delta means higher cost.
No threshold automatically retries CI.

Numeric compilation and execution, uncached Type 1 glyphs, SVG and raster
rendering use the 1,000-iteration fixture. Two small EPS jobs exercise
file input through FAST PNG output. These probes cannot establish full
corpus throughput, peak memory, visual fidelity or performance against
another engine. Use the [separate studies](../../PERFORMANCE.md) for context.

## Local reproduction

With JDK 25, Maven, Bash and Python 3.11+, create two disposable clean
checkouts named `base` and `head`. From their parent directory run

```sh
python3 -B head/benchmarks/performance/test_report.py
bash head/benchmarks/performance/run.sh
```

The runner replaces the base checkout's JMH sources, cleans both targets
and writes to `results/`. Use only trusted revisions locally.
