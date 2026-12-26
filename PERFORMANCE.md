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

## Rendering independent pages

Use `Java2DRenderer.renderPages(pages, viewport, parallelism, sink)` for
independent, already interpreted pages. The sink runs on the calling thread
in input order. Start with the smaller of the available processor count
and the number of images that fit in memory. Each output alone needs four
bytes per pixel. Allow extra space for temporary rasters and page objects.
The renderer limits in-flight images, but the sink must release images
after use to bound total memory. A failed page can leave an already
delivered prefix. Use a staging directory when the entire batch must succeed.

The lexer reuses short spellings within one cursor. Dictionary bindings
remain dynamic. Raster expansion uses consecutive format-specific loops
without requiring an incubator module. Measure the actual JVM and CPU
before attributing any improvement to vectorization.

With `--add-modules jdk.incubator.vector`, the JVM renderer also expands
RGB8 and RGBA8 images of at least 256 pixels. Add `-Dpostscript.vectorPng=true` to pack straight ARGB
for the FAST PNG writer and shared SPARSE packing routine. The scalar
tail never reads past the input. Use `-Dpostscript.scalarRgb=true` to
disable all three vector paths in a fresh JVM. Time compression separately
from packing. This switch does not change zlib or the ImageIO profiles.
