# JMH performance charts

Run full benchmarks with Maven, preserve each JSON result and record commit,
JDK, CPU, OS, fixture hashes and JMH configuration. Compare only equivalent
workloads and measurement environments. Smoke results validate the pipeline,
not performance improvements.

Generate chronological SVG charts (one per benchmark, parameter set and metric):

    python3 benchmarks/plot_jmh.py --output target/history baseline=baseline.json candidate=candidate.json

Requires Python 3 and Matplotlib. The supplied order defines the x-axis.
Missing measurements are gaps, not zeros. JMH score errors are shown when finite.
Time and allocation are separate charts, with original JMH units.
CI currently publishes single-run smoke charts; a persistent full-run history
and automated same-runner comparisons are follow-up work.
