# Performance strategy

Goal: competitive throughput, latency and allocation against pure Java interpreters and Ghostscript on the same supported workloads. No superiority is claimed without measurements.

## Execution tiers
1. Immutable reusable parsed program with predecoded builtin opcode candidates (implemented).
2. Compact instruction arrays and primitive/tagged operand storage (planned).
3. Per-execution dictionary version guards and bounded name lookup caches (planned). Never assume builtin names cannot be shadowed.
4. Profile-guided superinstructions and optional JVM compilation (planned). Preserve errors, dynamic lookup, execution budgets and graphics semantics.
5. Packed path storage and optional streaming output (planned). Preserve immutable snapshot API.

Avoid per-instruction plugin dispatch, global mutable caches, unbounded compilation and mandatory JIT warmup. Keep source and compiled execution APIs. Separate compilation cost from execution cost.

## Evidence
Use JMH forks and warmups for parse, cold end-to-end, repeated execution, numeric loops, name lookup and graphics. Record allocation per operation, peak RSS and throughput. Compare Ghostscript both process startup and persistent execution where supported, same inputs, output dimensions and quality. Include correctness checks and representative EPS fixtures. Report JDK, CPU, OS, heap, versions and raw results. Do not compare incomplete output against complete rendering. Gate optimizations on reproducible correctness and measured benefit, not architectural assumptions.

Current change has not been benchmarked. Enum dispatch is a candidate optimization, not a measured improvement.
