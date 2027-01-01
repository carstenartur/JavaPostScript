# Development with Maven

Requirements: JDK 25 or later, Maven 3.9 or later. Java target remains 25.

## Shared document runtime

JavaPostScript imports `io.github.carstenartur:document-bom:0.1.0` from
[Maven Central](https://central.sonatype.com/artifact/io.github.carstenartur/document-bom/0.1.0).
Use `mvn -C clean install` for strict checksum verification.
A normal checkout is sufficient. Change shared code in that MIT project,
publish a fixed release, then update `document.version` in the consumer POMs.
Use the same BOM when combining AFP and JavaPostScript. Keep the thin
interpreter and adapters on one application class path. Maven resolves one
copy of each shared module. Never mix standalone plugin assemblies into
that class path.

```sh
mvn -B clean install
bash scripts/build-plugins.sh
CP="target/classes:$(cat target/core.cp)"
```

The script installs both plugins locally, runs a Maven consumer with both
and checks that shared classes occur only once. It also exercises the
standalone ImageIO plugin in isolation. Only enable the plugins for
[trusted inputs](SECURITY.md). The interpreter alone does not install an
ImageIO provider.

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

For paired comparisons, run identical Maven commands from separate
checkouts in ABBA order on one host. Use distinct `jmh.output` paths.
The [local EPS comparison](BENCHMARKS.md) and the dedicated CI
comparison workflows use their own workload definitions.

## Verify a change

Run `mvn -B verify` for the default tests. The compiler enables all lint
warnings and treats them as errors. To compare with an installed Ghostscript,
run `mvn -B -Pghostscript -Dit.test=NumericDifferentialIT,ErrorDifferentialIT,DecoderDifferentialIT,PdfDifferentialIT,ExtendedDifferentialIT verify`.
Some decoder checks need an explicit `-Dpostscript.testCmykProfile=/path/to/default_cmyk.icc`.
The [corpus guide](corpus/README.md) lists additional generators. For JavaScript
or Wasm changes follow the [Chromium test instructions](browser/README.md).
The [shared conformance suite](conformance/README.md#shared-tests) checks
the same level-specific programs on the JVM and in the browser preview.
The [distribution guide](docs/PUBLICATION.md) covers packaging and notices.

For a new operator update the registry, docs/conformance.tsv and a focused
test covering operand order, errors and budget exhaustion. Check
`python3 scripts/audit-plrm.py` and `python3 scripts/audit-reference-operators.py`.
Use a small original input when adding a regression. Record the producing
tool and license of any new binary fixture.

The [JMH workflow](.github/workflows/benchmarks.yml) is manually dispatched.
The [normal rendering](.github/workflows/compare-normal-svg.yml) and
[EPS interoperability](.github/workflows/eps-interop.yml) workflows also
support explicit opt-in markers on same-repository pull requests.
The [desktop checks](integration/desktop/README.md) run on opening a
marked pull request. Ordinary CI and quality checks have separate triggers.
A skipped workflow provides no validation evidence.

## SpotBugs and print profiles

The [quality profile](QUALITY.md) runs SpotBugs on JavaPostScript
sources. The shared implementation lives in Document Core.
`ProductionProfileTest` verifies that the resolved release still honors
both print contracts.

- `Preflight.accept` tests parity only on positive one-based side numbers.
  `PrintJob.Side` rejects zero and negative values before the test.
- `SheetPlan.Builder.place` pairs sides only when their declared stock sizes
  match exactly. It rejects nonpositive and nonfinite sizes first. Even a
  one-ULP difference in either axis starts a new sheet.
