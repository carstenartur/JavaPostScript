# Measuring interpreter performance

Use the [benchmark protocol](BENCHMARKS.md) and choose a [process scope](benchmarks/PROCESS-SCOPES.md).
Generate the corpus once and run both revisions on the same files.
The Matplotlib fixture uses original Type 3 shapes. Earlier plots with
system font subsets have different workloads and cannot serve as baselines.

Keep raw runs, profiler recordings, generated figures and machine-specific
reports under `target/`. Store reviewed aggregate evidence with its release.
To inspect older studies use `git log -- benchmarks/` and `git show REV:path`.

For a decoder-only comparison, compile the same probe once and run each
build in two independent JVMs. Set BASE and NEXT to absolute JAR paths.

```sh
javac -cp "$BASE" -d target/probe benchmarks/ManagedInk.java
for jar in "$BASE" "$NEXT" "$NEXT" "$BASE"; do
  java -cp "$jar:target/probe" io.github.carstenartur.postscript.ManagedInk
done
```

Check the output checksum for each leg before comparing nanoseconds.
The synthetic transform does not measure document parsing or ICC performance.
