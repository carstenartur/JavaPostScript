# Development with Maven

Requirements: JDK 25 or later, Maven 3.9 or later. Java target remains 25.

The default build compiles the bundled document-core source. Run
`python3 scripts/check-document-core.py` from a Git checkout to check
the staged source tree against its pinned AFP tree and reject local drift.

For changes to shared code, edit AFP first. Copy its document-core/src/main/java
tree unchanged, stage it and record its reviewed Git tree in the checker.
Update the provenance in the SBOM generator and the shared library guide.
Use sibling checkouts named afp and JavaPostScript. Run this from AFP.

```sh
mvn -B -f integration/pom.xml -Ddocument.core.jar -Dpostscript.dir=../../JavaPostScript clean verify
```

This reactor uses one document-core JAR for both consumers. Never mix
standalone and thin builds in one output directory without cleaning.
For standalone release builds, omit the property and use a clean checkout.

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

The quality profile runs SpotBugs at maximum effort and low threshold.
`scripts/spotbugs-print.xml` scopes two false positives to the exact method
signatures in the shared document core. `ProductionProfileTest` exercises
both contracts.

- `Preflight.accept` tests parity only on positive one-based side numbers.
  `PrintJob.Side` rejects zero and negative values before the test.
- `SheetPlan.Builder.place` pairs sides only when their declared stock sizes
  match exactly. It rejects nonpositive and nonfinite sizes first. Even a
  one-ULP difference in either axis starts a new sheet.

Recheck these entries when updating the shared core and remove an entry
if its corresponding expression changes or SpotBugs stops reporting it.
