# JavaPostScript performance reviews

Before assessing speed, read [the dashboard guide](benchmarks/performance/README.md),
[process scopes](benchmarks/PROCESS-SCOPES.md), [prior evidence](PERFORMANCE.md)
and the latest applicable Warm JMH summary, including its warnings. State
the tested revisions and identify unavailable evidence explicitly.

- Use a warmed JVM and initialized libgs with per-document reset for service
  comparisons. Keep a fresh process on both sides for one-off CLI studies.
  Label mixed lifetimes as integration tests. Never generalize startup costs
  to interpreter speed, including for a CLI backed by a running service.
- Compare matching workloads, dimensions, quality, concurrency and resource
  budgets. Identify versions, settings, sample counts and output differences.
  Separate elapsed time, CPU time, throughput, allocated bytes and peak memory.
- Use paired data for regression claims. Inspect individual cases, fork
  variability and earlier optimizations. Investigate contradictory results
  before drawing conclusions. A warning calls for investigation. A clean
  check alone cannot establish equal performance.
- Keep external comparisons in separate, reproducible reports. Include results
  favoring either engine and qualify conclusions by corpus and output mode.
  Use the Adobe specification to judge language conformance.
- Preserve rendering and compatibility tests when optimizing. Follow the
  [clean-room policy](CLEANROOM.md). Keep external reference engines outside
  the runtime packages.
