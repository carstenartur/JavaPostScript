# Measuring interpreter performance

Start with the [warm JMH dashboard](benchmarks/performance/README.md) for
changes against main. For a service workload, see the independent
[72 dpi EPS study using initialized engines](benchmarks/warm-2027-01/README.md).

For one new process per input, see the [1,250-document comparison at
600 dpi](benchmarks/ps600/README.md). It includes startup and PPM output.
For [the integrated 600 dpi browser checks](docs/document-core.md#pr-217-integration),
measure opening, strip rendering and transfer separately from PNG encoding.
The desktop FAST PNG optimizations below affect compressed output and do
not measure Wasm RGBA delivery.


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

## Short-lived EPS previews on JDK 25

After `mvn package`, the training script reads the Document Core class
path from `target/core.cp`. Choose an unused cache path.

```sh
python3 scripts/train-raster-cache.py target/java-postscript-0.1.0-alpha.6.jar target/preview.aot
```

The script runs EpsRasterCli on the bundled EPS, checks the PNG against
a second launch with the cache
required, and prints the command for subsequent files. Use `--sample` for
a representative EPS. Keep the same JDK, class path and launch options.
Generate a fresh local cache after upgrading the JAR or JDK. The cache
contains JVM training data and is excluded from distribution. Training
cost is separate from preview latency. The script uses the portable path
to allow archiving the boot layer without extra incubator modules.

For batch tests, report both a fresh JVM and steady state. Compare the
same document order and include the first 100 pages separately. Keep the
same heap, processor limit and compilation settings for each pair.

FAST checks straight ARGB images of at least 262144 pixels for exact
indexed output. Black images use the alpha byte as their palette index.
For other images the bounded dictionary includes all four channels, even
RGB hidden by zero alpha. Too many colors or a long collision chain selects
RGBA before the header is written. Compare decoded samples across builds.

The preview rasterizer fills complete rows of axis-aligned rectangles
directly, retaining the four-by-four coverage rule at their edges. The
extended sampling budget is reserved for graphics with few text marks.
Repeated half-pixel origins in compact graphics can use a second glyph
mask phase. Both phases share the same memory limit. These choices are
heuristics. Report error changes for each page alongside pass counts.

## Long color runs and raster spans

For straight ARGB surfaces of at least 1,048,576 pixels, FAST samples 32
scanlines to decide whether to use a specialized DEFLATE block. This path
codes repetitions of the previous pixel at distance one (indexed) or four
(RGBA). It computes Adler-32 directly over runs. PNG filter None and the
decoded samples are unchanged. Sizes can increase on individual images.
The general zlib path remains available for denser images and widths
outside the 512 to 65536 range.

PREVIEW chooses a shared horizontal glyph phase policy from a bounded
scan of device origins. Grid alignment, orientation and rounding noise
at half-pixel ties inform that choice. These thresholds were tuned on
the regression corpus and need independent validation. Small circular
markers can use a finer flattening tolerance. Wide triangle and quad
rows with two crossings in each subrow bypass the coverage array in
their fully covered interior. The edge bands retain four-by-four sampling.

## Sequential pages with different sizes

For synchronous output, create one batch per worker and use it for the
whole job. The limit below retains at most 160 MB of pixel storage.

```java
var batch = renderer.batch(40_000_000);
// For each page, finish encoding before the next render call.
PngOutput.write(batch.render(page, viewport), path, PngOutput.Profile.FAST);
```

The borrowed image is valid only until the next render call. The ARGB
array may be larger than the image. Only read the active rectangle.
Never share a batch between trust domains or enqueue borrowed images
for asynchronous processing. Use render for independent images.
Pages above the retention limit still allocate their own image under
the renderer's page limit. Allow heap space for both buffers. For a
fixed size, renderInto with a caller-owned image is also available.

## Per-drawing and image conversion work

Stroke rendering transforms the current reusable path in place once
page-space clipping decisions are complete. AWT stroke outlines can also
be transformed in place when they are double-precision paths. The original
glyph cache is never modified. Gradient projection and quadratic coefficients
are prepared once per sampled window. The discriminant, root selection and
color evaluation still use double precision at each sample.

For 8-bit identity-decoded planar images, string chunks are interleaved
within the current row. Source procedures keep their original evaluation
order and each component retains its execution charge.
Unprofiled CMYK fallback conversion reads four consecutive components
per pixel. Profiled images still use the configured color transform.
The stroke painter retains the most recent affine transform and its
inverse for the duration of a single page or strip.

## Measured JVM FAST PNG comparison

At [265b4842](https://github.com/carstenartur/JavaPostScript/commit/265b484227cb3e6b93589bc140ac0fbc86832917)
versus bd451330, 1,000 first pages per resolution used PREVIEW, POLYGON,
FAST, one active JVM processor and a 40-million-pixel batch limit. Times
are summed CPU seconds on the rendering thread. These measurements predate
the shared source integration and do not measure browser or wall time.

| dpi | PNG before / after | Total before / after | Bytes change |
| ---: | ---: | ---: | ---: |
| 72 | 1.38 / 1.48 | 18.28 / 18.62 | +0.03% |
| 144 | 4.19 / 3.46 | 24.70 / 23.43 | −0.35% |
| 300 | 14.37 / 9.04 | 40.76 / 34.74 | −5.77% |
| 600 | 48.38 / 20.64 | 96.64 / 70.01 | −12.59% |

At 600 dpi, 375 PNGs shrank, 566 were byte-identical and 59 grew,
including one by 80.2%. A reverse-order run reduced total CPU time by
29.63%. At 72 dpi repeated runs showed no stable gain. Decoding the PNGs
reproduced the source pixels. All 4,000 comparisons retained the same
Ghostscript error sums.

## Previous-row matches in FAST PNG

For large images with long color runs, the specialized DEFLATE block
can use a second distance. It is the number of encoded bytes in one
scanline including its filter byte. Enable this only within the 32 KiB
window. Compare the original ARGB samples, including invisible colors,
and copy only whole runs up to 258 bytes. Reuse the same arithmetic
Adler-32 accumulation for literals, repeated pixels and row matches.

The 32-row sample permits an average of one run per 40 RGBA pixels or
112 indexed pixels with row references. Wider scanlines retain the
previous 192 and 384 thresholds. Textured images can still use zlib.
Heuristics affect size and CPU time per page. Decoded pixels are exact.
