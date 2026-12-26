# Development with Maven

Requirements: JDK 25 or later, Maven 3.9 or later. Java target remains 25.

Install the [pinned core](README.md#convert-your-first-eps) before the
first Maven invocation, including browser builds. Repeat the install when
changing core revisions because the snapshot coordinate stays the same.
For changes spanning both repositories, place JavaPostScript next to afp
and run the [integration reactor](https://github.com/carstenartur/afp/blob/2782cea472cb0b102e5de5d92c8a90480b6e57d3/document-core/README.md)
from the AFP directory. It uses a single copy of the core.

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

## Verify a change

Run `mvn -B verify` for the default tests. The compiler enables all lint
warnings and treats them as errors. To compare with an installed Ghostscript,
run `mvn -B -Pghostscript -Dit.test=NumericDifferentialIT,ErrorDifferentialIT,DecoderDifferentialIT,PdfDifferentialIT,ExtendedDifferentialIT verify`.
Some decoder checks need an explicit `-Dpostscript.testCmykProfile=/path/to/default_cmyk.icc`.
The [corpus guide](corpus/README.md) lists additional generators. For JavaScript
or Wasm changes follow the [Chromium test instructions](browser/README.md).
The [publication checklist](docs/PUBLICATION.md) covers packaging and notices.

For a new operator update the registry, docs/conformance.tsv and a focused
test covering operand order, errors and budget exhaustion. Check
`python3 scripts/audit-plrm.py` and `python3 scripts/audit-reference-operators.py`.
Use a small original input when adding a regression. Record the producing
tool and license of any new binary fixture.

Performance, JMH and allocation-profiling workflows are manual (`workflow_dispatch`)
so source or documentation changes do not repeatedly run expensive benchmarks.
Use local `mvn test` first; dispatch measurement workflows only when an explicit
comparison is needed. Normal CI, code quality, the EPS corpus and raster reference
checks remain automatic. A commit published with `[skip ci]` still needs the normal
validation before merging; do not treat a skipped check as green.
