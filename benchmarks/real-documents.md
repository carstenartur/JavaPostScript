# External PostScript and EPS comparison

Run locally with JDK 25, Ghostscript 10.05.1 and Python with Pillow. Keep input documents outside the repository. Treat downloaded PostScript as untrusted code. Use an isolated environment with no credentials or network and with time, memory and disk limits.

The frozen manifest identifies 1,000 individual files by SHA-256, source URL, archive member and DSC viewport. It contains 877 EPSF headers and 123 other PS headers. There are 909 Debian examples and 91 figures from arXiv source packages, across 121 archive URLs. Source families and figures from the same paper can be related. There is no claim of independent authorship, printer coverage or a representative market sample.

Selection requires a usable bounding box and a nonblank Ghostscript reference. The initial filter attempted to reject declared multi-page inputs. Deduplicate content and cropped RGB thumbnails, then reject cropped 16 by 16 mean hashes within three bits of an earlier selection. Balance sources with a seeded round robin. Freeze before testing Java. This set is now a regression corpus.

Compile benchmarks/RealRaster.java against the built JAR. Pass input, output PNG, x, y, width, height in points and dpi. The runner uses 12 million steps, a 256 MiB Java heap, one active processor and FAST PNG. Ghostscript uses png16m with 4-bit graphics and text antialiasing, a fixed viewport, translated origin, first page only and one rendering thread. Use a new process per document, alternate order by hash parity and measure wall time through PNG close. The five concurrent workers process separate pairs. These are cold latencies across files, including startup and contention. The memory limits are different mechanisms.

Report failures and blank output separately. Composite Java over white and compare 8-bit RGB. Divide the sum of absolute channel errors by 765 times the pixel count and separately by the total channel distance of the reference from white. Require both scores at most 0.02 and 0.20 respectively for a diagnostic pass. A pass can still hide missing text. Check exact equality separately.

For the operator audit run `java -cp "target/classes:$(cat target/core.cp)" benchmarks/OperatorProbe.java` at the repository root. The probe compares system dictionary types and selected empty-stack errors. CMap operators depend on dictionary context. Use the Ghostscript integration suite for valid programs. Neither test establishes full language conformance.

The five-plate fixture uses a 100 by 20 point viewport at 72 dpi with Ghostscript tiffsep. Compare the four process plates and Varnish independently with InkPlateRenderer. For ICC comparisons record black point compensation, intent and profiles with the measurements.

## Comparing multi-page documents and previews

A later audit found 29 inputs with multiple DSC page markers in the original 1,000-file manifest. Some generators only specify their count in the trailer. Keep these files in the original sample. Use the same first-page policy in both engines for previews. Retain the single-page run as a separate control.

The original invocation keeps geometric stroke widths, the single-page API, 12 million steps and no virtual files. The following preview settings have explicit trade-offs.

- `-Dpostscript.firstPage=true` stops at the first page event, just like the Ghostscript page selection. It also provides a private 1 MiB virtual stdout for programs that print diagnostics. It does not validate the rest of the document.
- `-Dpostscript.strokeCoverage=QUARTER_PIXEL` approximates coverage of thin strokes by widening nonzero outlines by one quarter of a device pixel. It can darken some lines. The default remains GEOMETRIC. Check differences per document.
- `-Dpostscript.steps=120000000` is a separate, higher-budget experiment for documents that hit the original step limit. Keep the 12-million-step result and record retry costs separately. The interpreter and user-facing CLI retain their bounds.

Installed URW Base 35 fonts improve the Java2D metrics on Linux. Use benchmarks/Widths.java with the release JAR on the class path to check the widths against the local Ghostscript installation. The tested characters are the 95 codes from 32 to 126 in each of 16 faces. Results depend on available host fonts. The face aliases for Fixed, LetterGothic, CourierNewBold, Century, GaramondNo8 and dialog are approximations.

The Java host can decode bounded Group 4 strips through its TIFF provider. Arbitrary CCITT options, automatic font distribution and native PDF Type 4 serialization of PostScript scratch arrays remain outside this subset. The PostScript version string is numeric for version cvr and version cvx exec. The package version remains available as systemdict /productversion get.

## Graphics coverage, color and multi-page runs

The PREVIEW setting preserves text outlines as a distinct path type, applies an approximate edge adjustment on sloping graphic contours and averages small reduced stencil masks on a four-by-four device grid. Keep QUARTER_PIXEL as the earlier comparison. Neither option changes GEOMETRIC. For CMYK, generate a host-side relative colorimetric table with black point compensation. Use the same input and output profiles as the reference installation.

```sh
python3 scripts/sample-cmyk.py "$ICC/default_cmyk.icc" "$ICC/srgb.icc" grid.bin --grid 21
javac -cp "$JAR" -d classes benchmarks/RealRaster.java
jar cf harness.jar -C classes .
java -XX:ActiveProcessorCount=1 -Xms16m -Xmx256m -Djava.awt.headless=true \
  -Dpostscript.firstPage=true -Dpostscript.steps=120000000 \
  -Dpostscript.previewTable=grid.bin -Dpostscript.strokeCoverage=PREVIEW \
  -cp "$JAR:harness.jar" RealRaster input.ps output.png 0 0 595 842 72
```

For complete manuals replace the first-page and step options with
`-Dpostscript.maxPages=200 -Dpostscript.steps=100000000` and give an output prefix.
Use a fresh directory per document. A bounded private stdout is available for diagnostics.
Compare all pages, recording partial outputs separately. The step ceiling is cumulative.

For repeated cold starts on JDK 25, train once on trusted, separate examples by adding
`-XX:AOTCacheOutput=renderer.aot` to a training invocation. Run measurements with
`-XX:AOTCache=renderer.aot -XX:AOTMode=on` and the identical JDK, class path and VM options.
Regenerate the cache after a build or JDK change. Report training cost and cache size separately.
Do not distribute locally trained caches or third-party color tables.

## Text placement and memory comparison

For Java2D use `new Java2DFontMetrics(true)` together with
`Java2DRenderer.StrokeCoverage.PREVIEW`. The EPS CLI pairs these when invoked with
`-Dpostscript.strokeCoverage=PREVIEW`. The default keeps text grouped. The optional
mode retains individual Type 1 glyph positions, shares immutable glyph geometry
and rounds in device space during rasterization. The original drawing coordinates
remain available to other renderers. Font-specific boxes use URW Base 35 AFM
metrics. The standard fonts still require appropriate local substitutes.

Small axis-aligned glyphs use a per-page coverage cache. The glyph sampler has a 131,072 pixel budget. Small
graphics share a 524,288 output pixel budget. A temporary
four-by-four sample surface is used only for the current mark. Path rendering
remains the fallback for larger geometry. The compact graphic sampler only runs
on previews of at most 550,000 pixels and 24,000 marks. Very thin axis-aligned
strokes retain one sample across their width. Check rotated text separately.

For Type 3 characters with a single reusable mask, PREVIEW aligns the origin
horizontally to a quarter pixel and vertically to whole pixels when both
source pixel dimensions are at most 2.01 device pixels, except when both
are in (0.25, 0.5] where direct averaging is retained. Reduced masks sample
neighbours to preserve stems. Near native scale the sampler allows a half
subpixel margin. Enlarged masks use sample centres. Off-band glyphs are
skipped before allocation. Each tile is limited to 65,536 pixels. The per-page
cache separates horizontal phases and paint colours, and stores at most
2,048 tiles totalling at most 131,072 pixels. Ordinary masks do not use
glyph placement. The original matrix and text advances remain unchanged.
These sampling rules approximate the reference and can still differ at edges.

For comparable memory measurements use one fresh JVM per manual for both
revisions, with `-XX:ActiveProcessorCount=1 -Xms16m -Xmx96m`. Record the operating
system peak RSS and page count. A lower heap ceiling alone can change RSS, so
keep the same ceiling on both runs. These are measurements of the sample,
not recommended input limits for arbitrary files.

RealRaster supplies an optional Interpreter.RasterDevice in PREVIEW mode.
Implicit coordinate transforms and currentmatrix expose top-down device
pixels, including the initial viewport translation. Explicit matrix operands
already specify their own coordinate system. initmatrix removes the initial
translation. Retained marks still use page points. The caller must match the
renderer scale and viewport to the device. Outline glyphs at a horizontal
half-pixel tie round left. RGB reductions with nearest-neighbour sampling
bias exact sample boundaries by one millionth of a source pixel.

PREVIEW rounds extents up after allowing one floating-point step of
multiplication error. Use renderer.pixelExtent for the device dimensions.
Fractional final rows are aligned to the bottom of the viewport.

## Raster compatibility checks

With an explicit raster device, simple Type 42 glyphs at integral pixel sizes
can use bounded TrueType instructions. This covers a subset of font functions,
control values, point moves and interpolation. Unsupported programs fall back
to the original outline. Advances and vector exports retain their font metrics.
Check with the default Ghostscript grid fitting enabled. For open round-capped
cubics, the small graphics sampler keeps end tangents when flattening. A
Separation preview interpolates between adjacent samples on a 512-entry
grid while the original tint remains available to plate output.

For sequential manual rendering, pass the previous result to
Java2DRenderer.renderInto only after the PNG writer finishes. This clears and
reuses a matching ARGB image. Consumers retaining previous pages should use
render. Measure thread allocations, sampled live heap and process peak RSS
separately. A smaller allocation volume need not reduce RSS.

Check CMap operators inside /CIDInit /ProcSet findresource begin. Include
overlapping inherited ranges, notdef fallback and vertical writing mode.
This does not validate all CID font resources or vertical punctuation.

### Large RGB output on the JVM

For a 595 × 842 point page at 1,200 dpi, the following writes 9,917 × 14,034
RGB triples in scanline order over white. Supply a buffered binary stream.
The caller closes it. A raw file has no header or embedded color profile.

```java
var renderer = new Java2DRenderer(1200 / 72.0, 20_000_000,
        Java2DRenderer.StrokeCoverage.PREVIEW);
renderer.writeRgb(page, new Viewport(0, 0, 595, 842), 384, 150_000_000L, out);
```

The renderer checks both the strip pixel budget and the separate full-page
budget before writing. It reuses the full-size strips. A short final strip
has its own surface. Smaller strips replay more drawing operations. Select
the strip size for the available heap and bound the output size separately.
A rendering or I/O error can leave partial output.

For a matched comparison, run each variant in a fresh JVM with
`-XX:ActiveProcessorCount=1 -Xms16m -Xmx96m`. Keep interpretation, page
selection, color table, output device and buffering identical. For the
baseline, render successive strips using `render` with bottom
`(height - start - rows) / scale`, height `rows / scale`, and the same width
in points. Read each pixel with getRGB and composite each channel as
`255 - a + (channel * a + 127) / 255` using integer division. Compare raw
bytes before interpreting timings. Clipping and preview sampling can differ
from a single full-size render. The new path uses the full page area when
deciding whether to supersample compact graphics, even for the last strip.

### Paired format measurements

Use trusted builds and preflighted documents only. Each TSV line holds the
input filename (without whitespace), x, y, width and height in points,
separated by tabs. Use one distinct path per document. The color table is
the 21 × 21 × 21 × 21 RGB table produced by scripts/sample-cmyk.py.

```sh
mkdir -p target/format-probe
javac -cp base.jar -d target/format-probe benchmarks/FormatProbe.java benchmarks/PairedFormats.java
for order in 0 1; do
  java -XX:ActiveProcessorCount=1 -Xms256m -Xmx768m -Djava.awt.headless=true \
    -cp target/format-probe PairedFormats base.jar candidate.jar 72.tsv cmyk21.bin 72 "$order" \
    > "72-$order.log" 2> "72-$order.err"
done
python3 benchmarks/formats_summary.py 72.tsv 72-0.log 72-1.log
```

Each process loads both builds in separate class loaders. The first 60
inputs in reverse order warm both versions. Each measured document runs
once per build per process. The first version alternates by document and
flips in the second process. The log records version (0 for baseline),
path, six main-thread CPU times in nanoseconds and four SHA-256 digests.
Failures appear on stderr and a dash marks an unavailable output.

1. Interpretation from preloaded bytes through first-page construction
2. PREVIEW rendering to ARGB
3. FAST PNG file encoding from that image
4. Independent RGB rendering to memory in strips of up to 384 rows
5. In-memory PDF generation from the page
6. SVG string generation from the page

Hashes, input reads and SVG UTF-8 conversion are outside the measured stages.
The summary checks output stability across both runs and versions. It reports
sums and medians of per-document means, excluding unavailable outputs for
the affected stage only. The raster + PNG row adds stages 2 and 3. RGB already
includes rasterization. These times exclude JVM startup, GC worker and compiler
threads and I/O waits. Report per-document medians alongside totals because
a single complex page can dominate the sum.

### Isolating interpretation

Compile benchmarks/InterpretProbe.java alongside the two classes above and
append `--interpreter` after the order argument. Each line contains the
build index, input path, main-thread CPU nanoseconds, elapsed nanoseconds,
main-thread allocated bytes and drawing count. The interval starts before
constructing the interpreter and ends at the first page. It includes
decoding, operator execution and construction of the display list. Input
file reads, rendering and encoding are outside this interval. Use JDK 25
with thread CPU and allocation counters enabled. Compare identical JARs as
a noise control and run both orders with unchanged limits and heap size.

For correctness run the regular format comparison separately. A drawing
count alone cannot establish equivalence. A source containing an ASCII85,
Flate, LZW or RunLength filter name can include a dormant fallback branch.
Use separate known workloads to measure the effect on individual decoders.

To investigate tails, rank documents separately by change in interpretation
and rasterization CPU time. Repeat the largest regressions in alternating
order using the same device, heap and input. Record the two stage medians
separately. A 600 dpi subset limited by pixel area is not interchangeable
with the 72 dpi corpus. The former selects smaller page bounds.

### Comparing FAST and SPARSE PNG

Use `-Dpostscript.pngProfile=SPARSE` with EpsRasterCli or choose
`PngOutput.Profile.SPARSE` for low-latency output when file size is secondary.
This opt-in encoder packs horizontal repeats of whole RGBA pixels using
fixed DEFLATE codes. It preserves alpha and hidden RGB. It can produce much
larger files than FAST, especially when rows repeat vertically. The default
is unchanged. For straight ARGB the encoder samples 16 rows near the centre
column, up to 512 pixels each. More than one colour transition per eight
sampled pixels, widths below 64, or fewer than 65,536 pixels select FAST.
This heuristic can miss detailed regions. Other image types use the same
ImageIO path as FAST.

Compile FormatProbe.java and PngProfiles.java against the candidate JAR.
For each DPI and both order values (0 and 1), run:

```sh
java -XX:ActiveProcessorCount=1 -Xms256m -Xmx768m -Djava.awt.headless=true \
  -cp candidate.jar:target/format-probe PngProfiles "$dpi.tsv" cmyk21.bin "$dpi" "$order"
```

The two profiles share one render. The first 60 documents warm the JVM.
Columns are input path, interpretation, rasterization, FAST encoding,
SPARSE encoding (main-thread CPU nanoseconds), both byte counts, and the
FAST file SHA-256 for comparison with the previous build. A dash indicates
a failed raster. Each SPARSE file is decoded with ImageIO and checked
against every ARGB pixel outside the timers. The combined costs use
the same interpretation and rasterization times for both profiles.

### Straight-edge scan conversion

For a focused comparison compile `benchmarks/ScanPrimitives.java` against
the candidate JAR. Use JDK 25 with `-Xbatch -XX:ActiveProcessorCount=1
-Xms128m -Xmx512m`. Each seeded page contains 4,096 solid marks. The first
column identifies lines (2), triangles (3) and seven-sided polygons (7).
Subsequent fields are DPI, iteration, mode (0 Java2D, 1 polygon), main-thread
CPU nanoseconds and an image hash. There are four warmup pairs followed by
eight measured pairs in alternating order. This measures a prebuilt page
including allocation. A hash tests repeatability within a mode. Compare RGB
pixels separately for fidelity.

For the full comparison use the same 1,000 first pages and DSC viewports at
72, 144, 300 and 600 dpi. Both Java modes use PREVIEW on the same display
list. Compare uncompressed top-down RGB over white to Ghostscript ppmraw
with four-bit text and graphics antialiasing and one rendering thread.
Use the same per-document mean error and ink-relative criteria as above.
Record Java raster time separately from interpretation plus RGB file output.
For Ghostscript report process CPU and CPU after initialization separately.
The latter still includes device finalization. Avoid interpreting differences
between Java main-thread CPU and Ghostscript process CPU as a portable
throughput ratio.
