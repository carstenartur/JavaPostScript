# Dispatch and managed CMYK experiments, 2026-12-26

## Managed ink

[ManagedInk.java](ManagedInk.java) measures interleaved DeviceCMYK decoding
with a cheap synthetic transform, 1024 × 128 pixels and 16 bits per component.
It excludes parsing, ICC setup, page rendering and output compression.
Run each JVM with 100 warmups and 100 timed decodes, using the same probe
class against the two runtime JARs in base, next, next, base order.

```sh
javac -cp "$BASE" -d target/probe benchmarks/ManagedInk.java
for jar in "$BASE" "$NEXT" "$NEXT" "$BASE"; do
  java -cp "$jar:target/probe" io.github.carstenartur.postscript.ManagedInk
done
```

Temurin 25.0.5+8 on shared Linux, with concurrent release checks.
Baseline #214 (1a398fab) and the [candidate](../docs/RELEASE-NOTES.md)
both produced the same final rolling RGB checksum (-4086254884020045024)
in each round. [Raw nanoseconds](managed-ink-ns.json) give these pooled results.

| Build | Median ms | p95 ms |
| --- | ---: | ---: |
| #214 | 4.416 | 4.767 |
| Candidate | 2.072 | 2.269 |

The direct path avoids a 32 KiB double row for this width and copies no
pixel subarrays. A real ICC transform may dominate the remaining costs.

## Adaptive dispatch experiment

For dvips, -Dpostscript.operatorPairs=true reported 29,135 dynamic
transitions but just 43 adjacent bound pairs. A local prototype checked
unbound exch dup and pop pop after 16 procedure executions. It resolved
both names on each hit, guarded stack space and execution budget and
fell back for instrumentation and protected execution. It was excluded
from the candidate.

JavaBatch ran one JVM per leg in baseline, lazy, adaptive, adaptive, lazy,
baseline order. Each used 200 warmups and 100 measurements. Final PNG
hashes agreed across the six legs for each file. Medians in milliseconds
compare #214, lazy procedure compilation alone and lazy plus fusion.

| EPS | #214 | Lazy | Adaptive |
| --- | ---: | ---: | ---: |
| dvips | 6.109 | 6.283 | 6.257 |
| Gnuplot | 2.920 | 2.780 | 2.855 |
| Graphviz | 2.270 | 2.307 | 2.317 |
| Inkscape | 1.417 | 1.434 | 1.361 |
| Matplotlib | 2.054 | 1.885 | 1.867 |

The adaptive result is mixed. Lazy compilation avoids creating instruction
arrays for unexecuted templates. Neither experiment demonstrates an
overall speedup. Next measure name resolution with per-dictionary revision
guards and invalidation on begin, end, restore and dictionary writes.
