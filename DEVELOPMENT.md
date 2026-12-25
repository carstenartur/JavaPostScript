# Development with Maven

Requirements: JDK 25 or later, Maven 3.9 or later. Java target remains 25.

| Task | Command |
|---|---|
| Compile | mvn compile |
| Unit tests | mvn test |
| Full verification | mvn clean verify |
| Install locally | mvn clean install |
| Single test | mvn -Dtest=InterpreterTest test |
| JMH smoke | mvn -Pbenchmarks,benchmark-smoke verify exec:exec@jmh |
| Full JMH | mvn -Pbenchmarks verify exec:exec@jmh |
| Numeric benchmark | mvn -Pbenchmarks verify exec:exec@jmh -Djmh.include=.*executeNumeric.* |
| Custom size | mvn -Pbenchmarks verify exec:exec@jmh -Djmh.iterations=1000 |

JMH runs in an external JVM, with its own forks and GC profiler. Results are in target/jmh-results.json by default. Override jmh.output, jmh.forks, jmh.warmup, jmh.measurements, jmh.warmupTime and jmh.measurementTime as needed. Use a clean build for published measurements. Do not treat smoke measurements as evidence.

For paired comparisons, check out baseline and candidate in separate directories and run the same Maven command in ABBA order on the same host, with distinct jmh.output paths. The existing CI comparison workflows still orchestrate checkout and aggregation separately; migration to a common local comparison driver is pending.

Future Maven entry points: CLI conversion, Ghostscript differential integration tests, architecture verification, release packaging and Maven Central publication. These are not implemented yet.

Performance, JMH and allocation-profiling workflows are manual (`workflow_dispatch`)
so source or documentation changes do not repeatedly run expensive benchmarks.
Use local `mvn test` first; dispatch measurement workflows only when an explicit
comparison is needed. Normal CI, code quality, the EPS corpus and raster reference
checks remain automatic. A commit published with `[skip ci]` still needs the normal
validation before merging; do not treat a skipped check as green.
