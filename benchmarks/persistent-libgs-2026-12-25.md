# Persistent initialized libgs comparison

[Run 51830012008](https://github.com/carstenartur/JavaPostScript/actions/runs/51830012008), commit caec97ff8a39216a0684024f8ef0f0d70c1b11d2. Same runner and EPS bytes. All 1000 native output images matched Ghostscript CLI RGB exactly.

| Fixture | Java JMH mean ms | Java JMH error ms | libgs mean ms | libgs median ms |
|---|---:|---:|---:|---:|
| Inkscape | 0.952458 | 0.068496 | 1.257687 | 1.252878 |
| Matplotlib | 1.399983 | 0.058911 | 1.491612 | 1.490372 |
| Graphviz | 1.706675 | 0.047424 | 2.499906 | 2.469396 |
| Gnuplot | 2.595138 | 0.030612 | 2.918279 | 2.909761 |
| dvips | 8.750288 | 0.317351 | 4.837113 | 4.769758 |

Java lower mean in four fixtures; dvips remains 1.81x slower. No startup or one-time native initialization timed. Sampling protocols differ (JMH vs 100 native timed conversions); native uncertainty not yet quantified. Native writes numbered output files, Java overwrites one output. Repeated same-document isolation checked via output equality, mixed-document isolation not established. RGB output equivalence is native vs native CLI, not exact Java vs native. No universal superiority claim. Next: matched time-based sampling, equivalent output naming, mixed-document isolation, dvips profiling.
