# Shared library build and PDF export

[Document Core](https://github.com/carstenartur/document-core) owns the
MIT-licensed shared code. Its Maven BOM pins the page contracts and SPI,
portable rendering, PDF and SVG writers, desktop settings, analysis and
print modules. The [build instructions](../DEVELOPMENT.md) show how to
consume these alongside AFP without copying Java source.

JavaPostScript owns `PostScriptInput`. It advertises both the legacy
`PrintInput` and the shared `DocumentInput` services. The descriptor marks
PostScript as executable code. Allow it only in a host that explicitly
accepts this effect and [isolates untrusted jobs](../SECURITY.md).
The separate ImageIO and FOP providers retain their existing opt-in
installation and automatic discovery behavior.

A JVM host can discover providers from a trusted class loader. Calling
`catalog.input("ps")` rejects the executable format by default. To accept
that specific effect for a trusted job, select the input explicitly.

```java
var catalog = PluginCatalog.discover(PostScriptInput.class.getClassLoader());
var input = catalog.input("ps", "default", "postscript", Set.of(Descriptor.Effect.EXECUTE_CODE));
var output = catalog.output("pdf");
```

The catalog and descriptor are in `io.github.carstenartur.document.spi`.
The legacy `PrintInput` and direct interpreter APIs still require the
caller to enforce the trust boundary.

## Build and validate the portable engines

```sh
mvn verify
mvn -Pbrowser -DskipTests package
python scripts/check-vector-pdf.py target/browser/postscript.js "$ICC" verapdf
python scripts/check-vector-pdf.py target/browser/postscript.wasm "$ICC" verapdf
```

The Python checks need Playwright, Chromium, PyMuPDF and a trusted sRGB display profile.
Set CHROME_BIN for a local Chromium executable. Both tests load local assets,
render four pages, sample image and gradient colors with PyMuPDF and run
the external PDF/A-2b validator. They also check RGBA output directly.

The JVM PdfRenderer still handles device inks, shading functions, rasters
and print settings. PdfObjects writes the common PDF structure and PDF/A-2b
metadata. PostScriptPage adapts paths, raster images and simple RGB gradients to the neutral Page
contract. The raw TeaVM ES module and Wasm exports provide
`renderVectorPdf(source, budget, width, height, profile, id)`. Width and height
are points at origin (0,0). Pass two nulls for ordinary PDF. For PDF/A use a
trusted sRGB ICC profile and fresh 16-byte identifier, each as a binary string.
The return value is a binary string. Convert it with
`Uint8Array.from(result, c => c.charCodeAt(0))`. The output limit is 32 MiB.
This entry point consumes one page at a time. Images up to one million pixels
use straight ARGB with an optional soft mask. Interpolation is rejected for
archival output. Axial and radial DeviceRGB shading with a unit domain and
linear Type 2 function stays vector. Meshes, stencil clips, duplex and
print-specific inks require the native renderer. Run the module in a worker
and validate archival results. The npm API includes [raster navigation](../browser/README.md#raster-navigation) alongside SVG.

The JS and Wasm modules also export
`renderRgba(source,budget,width,height,columns,rows)` for a single page.
Convert the returned binary string with Uint8ClampedArray.from and charCodeAt(0).
Output uses four bytes per pixel, RGBA, white background, top row first.
The portable renderer handles filled contours, cubic paths, dashed affine strokes,
caps, joins, winding and even-odd clips, nearest-neighbor raster images, axial and concentric
radial gradients. Unsupported operations fail explicitly. The limit is
four million pixels and 16,384 per axis.

For high-resolution output use
`renderRgbaBand(source,budget,width,height,columns,rows,top,bandHeight)`.
Columns and rows describe the full page in pixels. Top is zero-based.
Pass the remaining height for the final partial strip. The worker keeps
one interpreted page keyed by source, execution budget and page dimensions.
Call `clearRasterPage()` to release it early. `setRasterFonts(fonts)` accepts
the packed host-font string used for SVG (name, colon, byte count, colon,
binary string for each face). It invalidates the page. An empty string resets
the worker to embedded fonts. Process one
strip at a time and discard partial output on failure. A logical page can span
100 million pixels (16,384 columns and 32,768 rows maximum). Strips are
limited to four million pixels. The PNG and PDF encoders retain their
64-million-pixel and 16,384-per-axis limits. JVM callers can
reuse one PostScriptPage with RasterPage.renderBands.

Use `exportRaster(source,budget,width,height,columns,rows,bandHeight,pdf,sink)`
for direct output. Set pdf to true for an image-only PDF or false for PNG.
The synchronous sink receives binary strings. Convert each with
`Uint8Array.from(chunk,c=>c.charCodeAt(0))`. Discard partial output on error.
Use renderVectorPdf for vector and archival output.

Set RASTER_GS=1 for the optional Ghostscript comparison in
scripts/check-vector-pdf.py. It covers nine combinations of caps and joins
on 600 dpi pages with dashed curves. RASTER_600=1 adds a 4,960 × 7,016
strip timing for one rule including source interpretation. Run both against
the JavaScript and Wasm builds. Use a matching document-core build.

PortableTrueType and CffOutline use the shared font primitives. The host decoder
delegates JPEG and CCITT to the desktop package. The portable provider handles
bounded Group 4 strips and JPEG. The JVM polygon path keeps PostScript clip and
stroke eligibility in this repository and delegates scan conversion to the library.

<a id="portable-jobs-on-this-branch"></a>

## Portable jobs

The [job contract](https://github.com/carstenartur/afp/blob/84e8609c53a73300676b662baf589a6a6865a600/docs/document-jobs.md)
connects AFP and PostScript to the same portable PDF, SVG and raster targets.
The [current build](../DEVELOPMENT.md) shares one set of Maven modules
with AFP. The historical alpha.6 distribution contains its own core.

```java
var source = PostScriptSource.stream(vm, input, 612, 792);
var limits = new DocumentJob.Limits(2_000, 500_000_000L, 8_000_000_000L, 4_000_000);
var target = new PdfDocument(output, fontBytes);
DocumentJob.Usage usage = DocumentJob.run(source, target, limits);
```

Use PostScriptSource.program for String input. The browser vector PDF
entry point emits pages directly to the sink. It retains the output
PDF and its resources, without building a list of all graphics models.

Each target reports available operations via capabilities(). Missing
optional features fail with page context. Source and target streams
remain caller-owned. Limits cover page count, replay work, source image
pixel visits and RasterTarget band storage. Keep the interpreter budget,
the PDF byte ceiling and the worker deadline. These limits cannot
predict the whole process memory footprint.

## PR 217 integration

The merged source combines the PostScript changes at 265b4842 with
the portable branch at 56ddad5f and document-core at 2782cea4.
The portable scanner owns the optimized rectangle and wide-span paths.
Quarter-pixel coverage, RGB destination opacity and clip bounds are
shared with the general scan. The desktop PNG writer, shading and image
optimizations stay in JavaPostScript.

The integration reactor passed 21 core tests, 214 AFP tests and 698
PostScript tests with no skips. The README commands produced a 120 × 40
PNG and single-page PDF. The JVM example and both raw browser modules
passed the supplied PDF/A-2b checks with veraPDF.

### Integrated 600 dpi check

Chromium with WebAssembly GC passed all 1,250 distinct first pages
against the existing Ghostscript RGB references. The acceptance criteria
remain RGB MAE at most 2%, error relative to reference ink at most 20%
and nonempty output. Source SHA-256 values were checked across both sets.

| Set | Passed | Mean MAE | Maximum MAE | Maximum relative ink error |
| --- | ---: | ---: | ---: | ---: |
| Original | 1000/1000 | 0.089276% | 1.359064% | 15.215363% |
| Additional | 250/250 | 0.064569% | 1.000110% | 11.474645% |
| Combined | 1250/1250 | 0.084334% | 1.359064% | 15.215363% |

Compared with the packed-transfer run, all three measurements matched
on 1,249 inputs. For original index 128, type42_without_prep.eps, relative
ink error fell from 13.0481% to 9.7269%. The separate 21-case Wasm run
again passed 20 checks. The matching blank page failed the nonblank gate.

The median was 133.10 ms and p95 was 1387.00 ms for opening, rendering
and copying pixels. Sampled Chromium tree PSS including verification
peaked at 557.1 MiB across the two original-set shards and 603.9 MiB
on the additional set. The previous combined peak was 542.5 MiB. Other
local tests overlapped part of the run. These figures are observations,
not a controlled performance comparison. The full check covers first
pages in Wasm only. Both engines ran the smaller browser smoke tests.

## Measurement history

The following historical runs record how the device and transfer code
changed. Their timing and coverage numbers describe earlier revisions.

### External EPS corpus at 600 dpi

From the corpus root run the following against a compiled Wasm target.
The local input set, fonts and Ghostscript images are separate from this repository.

```sh
python /path/to/scripts/check-raster-corpus.py /path/to/target/browser --fonts fonts --cmyk cmyk21.bin > results.jsonl
```

Use the original 1,000-row 72.tsv manifest with point extents and the gs98
RGB references. The test subtracts the EPS origin and computes physical
dimensions from rounded-up pixel extents at 0.12 pt per pixel. Each of three
workers took every third entry with --start 0, 1 or 2 and --step 3.

### Initial measurements

The original test supplied Liberation Sans, Serif and Mono under Helvetica, Times
and Courier aliases with regular, bold, italic and bold-italic variants
within the four-million-byte font budget. Missing faces can affect results.

| Renderer | Attempted | Within tolerance | Outside tolerance | No image |
| --- | ---: | ---: | ---: | ---: |
| Desktop PREVIEW, POLYGON, FAST | 1000 | 1000 | 0 | 0 |
| Chromium Wasm, portable RasterPage | 1000 | 561 | 62 | 377 |

The test requires nonblank output, mean absolute RGB error at most 2% of
full scale and absolute error at most 20% of reference ink mass. Desktop
used the existing Bench121 harness on the first page, 120 million operations,
native font metrics and JPEG, with PNG verification. Wasm used the single-page
adapter, 256-row strips and the existing one-million-operation limit. The two
profiles differ. Across desktop pages, mean error was 0.0767% of full scale.
Across 623 completed Wasm images it was 0.6620%. Of 377 failures, 128 reported
execution limits, 55 limitcheck, 47 unsupported fills, 34 missing Symbol
metrics, 34 browser limits and 19 native inks or halftones.

Desktop median CPU time was 62.6 ms including interpretation, rasterization
and PNG, excluding quality checks. Wasm median wall time for completed pages
was 66.0 ms including interpretation and RGBA transfer to JS, excluding PNG
and reference comparisons. Do not rank the two engines by these different
timings. Use separate processes for memory checks without loaded references.

### First-page device profile

Use `openFirstRaster(source,budget,columns,rows,dpi)` once per document, then
`readRasterBand(columns,rows,top,count)` with the same dimensions, and
`clearRasterPage()` in a finally block. The physical raster device is visible
to the program. For strict single-page input use `openRaster` with page extents
in points. Limit untrusted jobs separately with a worker deadline. The caller
can allow up to 120 million interpreter operations and 10 million input bytes.
Image capacity scales with input and device size up to 8 million pixels and
25 million component samples. A higher execution ceiling can increase cost.

The December 2026 run used the first page at 600 dpi, three Chromium workers
with Wasm GC, up to 512 rows per strip and a new tab every 30 cases. Supply
31 URW Base35 OTF files (omit URWGothic) via `--base35` or the equivalent
`--fonts` pack. The full API permits 35 faces. The pack SHA-256 was
`25838f76369b4276dd45add5d04f5e26b1c7189a4cdcb639b0e4399461550d72`.
The supplied 21⁴ CMYK-to-RGB table SHA-256 was
`9ca11fd57dde77add8c0b4f9033c6f6206a1f26df4f6951596f03295b0bdced7`.
Call `setRasterCmyk(21,table)` with a binary string or reset with grid zero.
Host resources are external. Spot colors use alternate display colors and
overprint uses a multiplicative RGB approximation. Threshold screens use
page coordinates. These previews cannot certify plate separations.

Of 1,000 distinct inputs, 982 passed, including every one of the original
561 passes. Fourteen were outside tolerance. Two hit the raster work limit,
one required an unsupported fill and one requested native duplex output.
All four count against the pass rate. Both original error bounds and the
nonblank check remained fixed. Resource ceilings, fonts, color conversion
and first-page handling changed, so the two runs do not isolate any one fix.

For 996 completed images the unweighted mean RGB MAE was 0.2155% of
full scale. Median and nearest-rank p95 for interpretation, rasterization
and RGBA transfer were 148.25 and 1,569 ms, excluding PNG, source loading
and reference comparison. Concurrent local tests can affect timings.
Sampled peak PSS was 694.8–739.7 MiB per Chromium process tree with the
streaming reference comparison active. See the AFP raster report for
separate export measurements.

### Historical 99.5% acceptance check

The comparison script defaults to 192 rows. The prepared page
retains a reusable band reader including the pixel array, masks and binary
transfer buffer. A short final strip returns exactly its valid rows. Drop
the prepared page after each case. This matters when comparing hundreds
of pages in one tab. The reader is local to the current worker and page.

Legacy Symbol cmaps that encode Greek letters at PostScript byte slots
now use the Symbol encoding to look up Unicode requests. Ordinary Unicode
faces retain their Unicode lookup. The print preview combines the touched
quarter-pixel edge samples of graphical contours with the interior before
applying opacity and clipping. Text uses separate outline coverage. A
raster preview can display a page requesting duplex. The physical sheet
setting still requires a native output path. Curves wholly above or below
a strip keep their endpoints and skip unnecessary subdivision.

Run the following from the corpus directory with the two checkouts as
siblings. Set PS to the absolute JavaPostScript checkout. Use the same
host fonts and CMYK table as above. The optional Linux memory probe needs
psutil. Each JSONL row includes its index and source, RGB error, relative
ink error, output ink mass and milliseconds, or an explicit failure.

```sh
export PYTHONPATH="$PS/../afp/tools"
for start in 0 1 2; do
  python "$PS/scripts/check-raster-corpus.py" "$PS/target/browser" \
    --fonts urw --cmyk cmyk21.bin --runtime wasm --measure \
    --start "$start" --step 3 > "shard-$start.jsonl" &
done
wait
python "$PS/scripts/verify-raster-results.py" shard-{0,1,2}.jsonl
```

The verifier requires 1,000 distinct inputs and at least 995 passes.
Every first page must be accounted for. A missing image counts against
the pass rate. Interrupted or duplicate shards fail verification.
Use `--runtime js --indices 15 114 169 273 317 371 376 387 407 532 611 640 669 699 793 893 978 981 983`
to check the same 19 targeted cases in JavaScript. Omit the sharding flags
for this subset. The full-corpus claim applies to Wasm GC.

### Measured 600 dpi results

The final three-process Chromium run passed 1,000/1,000 in a single sweep
without replacing failed entries. The worst mean RGB error was 1.445%
of full scale and the worst error relative to reference ink was 15.419%.
All 982 prior passes were retained. Of the 996 previously rendered cases,
618 had a smaller MAE, 366 were unchanged and 12 had a larger MAE.
The largest increase was 0.342 percentage points on cdda.eps. Four more
inputs produced images. Mean per-page MAE was 0.10764% across all 1,000.

| Three workers, 600 dpi | Previous | New |
| --- | ---: | ---: |
| Completed images | 996 | 1000 |
| Median parse, raster and transfer (ms) | 148.25 | 140.25 |
| Nearest-rank p95 (ms) | 1569.0 | 1333.9 |
| Peak PSS per Chromium tree (MiB), shard 0 | 739.7 | 638.2 |
| Shard 1 | 694.8 | 565.9 |
| Shard 2 | 708.0 | 527.4 |

This includes streaming the reference in the process memory measurements,
but only interpretation and RGBA band delivery in the timer. PSS is
sampled, not an allocation counter. The peak values occur at different
times. Other concurrent work and the difference in completed inputs limit
speed comparisons. An early run was interrupted by browser crashes during
a concurrent build. A two-worker control run passed 999/1,000 with one tab
crash at index 15. The other 999 results agreed exactly in MAE, ink ratio
and output mass with the final run. The separate 19-case test passed in
both JS and Wasm with identical error metrics. The nine small stroke tests
averaged 0.2961 gray levels of error against Ghostscript in both runtimes.

### Streaming and print coverage

Use `streamRasterBand(columns,rows,top,count,sink)` on a prepared page
to synchronously receive binary RGBA strings of at most 65,536 bytes.
Accumulate the fragments into one destination typed array. A fragment
can end in the middle of a row. Discard partial results on failure.
The contiguous `readRasterBand` API remains available. The comparison
script reuses one destination across bands, including the last short one.

Graphic zero-width strokes now use one sample on the 4×4 device grid.
The scan converter ignores floating-point noise around exact sample
boundaries. It uses the shared coverage-to-opacity table for opaque marks.
The PostScript adapter detects adjacent fills with the same segment types,
clip identity and small RGB differences as possible gradient steps. It uses
centre coverage for those fills to avoid expanding each step. This is a
preview heuristic. The interpreter and vector path data are unchanged.

For a separate multipage probe use `scripts/Multipage600.java` on a Letter
document and supply a new, empty output directory. Classpath CP contains
the JavaPostScript and document-core classes. For the long test only,
allow 600 million operations for the entire job.

```sh
java -Xmx224m -XX:ActiveProcessorCount=1 -Dbenchmark.operations=600000000 \
  -cp "$CP" scripts/Multipage600.java cplusplusus.ps output 1,545,1089
```

The test used Debian c++-annotations-ps, SHA-256 of decompressed input
`f6010413be40f6f9c1dae3c58ea585df6aa81a020cd909493614b80163fd1472`.
With the 120 million operation ceiling the interpreter emitted 329 pages
before reaching the limit. The separate 600 million run emitted 1,089
pages and rasterized three at 5,100 × 6,600. Sampled JVM peak PSS was
121.6 MiB. Ghostscript used png16m, fixed Letter media, 600 dpi, four-bit
text and graphics antialiasing and equal FirstPage and LastPage.

| Page | RGB MAE % | Absolute error / reference ink % |
| ---: | ---: | ---: |
| 1 | 0.07859 | 14.585 |
| 545 | 0.64713 | 15.050 |
| 1089 | 0.02098 | 10.121 |

### Chromium WebAssembly first-page comparison, 2026-12-26

With the shared AFP kernel built alongside this revision, all 1,000
original inputs and 250 additional SHA-256-distinct inputs (230 EPS,
20 PS) passed against Ghostscript at 600 dpi. The limits remain 2% RGB
MAE, 20% error relative to reference ink and nonempty output. These
are first-page checks on a selected corpus. They do not measure full
document conformance.

| Set | Mean MAE % | Max MAE % | Max relative ink error % |
| --- | ---: | ---: | ---: |
| Original 1,000 | 0.08928 | 1.3591 | 15.215 |
| Additional 250 | 0.06457 | 1.0001 | 11.475 |

Compared with e7344aa0 and AFP 868d58c8, 626 original inputs improved,
360 stayed equal and 14 had higher MAE (up to +0.1961 percentage points).
The previous twelve regressions all recovered against the earlier
982-pass run. JavaScript matched WebAssembly MAE on those twelve.
Detection of discrete colour ramps uses adjacent fill types, path
command sequences, clipping and colour differences. It can also match
unrelated shapes with a similar colour.

Sampled maximum Chromium tree PSS across the three original-set shards
fell from 638.2 to 549.6 MiB including reference comparison. The new
median of 288.2 ms includes filling the typed pixel array, which was
missing from the earlier timing. Concurrency also varied between runs.

For matched timing, run check-raster-corpus.py with --measure --start 0
--step 25 and identical Base 35 and CMYK inputs. Each of four fresh
Chromium processes ran serially on the same 40 pages. The script times
opening, rendering, transfer and typed array copy, excluding comparison.
All 160 checks passed. The two runs per version totalled 45.293 s
before and 50.487 s after (+11.5%). Pooled medians were 230.3 and
317.2 ms respectively. The memory savings come with a throughput cost
on this sample.

| Order | Build | Timed sum s | Peak process tree PSS MiB |
| ---: | --- | ---: | ---: |
| 1 | baseline | 23.198 | 598.2 |
| 2 | streamed | 24.830 | 526.7 |
| 3 | streamed | 25.658 | 540.6 |
| 4 | baseline | 22.095 | 555.2 |

### Packed browser delivery and selected pages

The browser API retains readRasterBand and streamRasterBand. For opaque
RGBA output, copyRasterBand sends groups of up to eight 32-bit words
directly to a synchronous sink. Offsets and counts are in pixels.
The first byte is red in little-endian memory. Use the actual count for
the last group, or use an exact-length Uint32Array view as in
scripts/check-raster-corpus.py. Big-endian clients can keep the byte
stream API. Reuse an output buffer only after consuming the previous
band.

openRasterPage(source, budget, columns, rows, dpi, number) accepts a
one-based page number. It starts at the beginning of the job on each
call, executes prior definitions and page operations, discards completed
earlier pages and stops at the selected boundary. It is not a seek index.
Later pages can exhaust the same 120 million operation ceiling that
applies to the first page. Clear the page when finished.

For trusted local inputs, create a two-column cases file with a zero-based
manifest index followed by a one-based page number. Run these commands
from the directory containing 72.tsv, the source files and the sampled
colour table. Use absolute paths for the script and browser directories.

```sh
python "$scripts/reference-raster-pages.py" cases.tsv
for runtime in wasm js; do
    python "$scripts/check-raster-corpus.py" "$modules" --runtime "$runtime" \
        --base35 "$faces" --cmyk cmyk21.bin --cases cases.tsv > "selected-$runtime.jsonl"
done
```

The helper uses Ghostscript with fixed media at 600 dpi, four-bit text
and graphics antialiasing and equal FirstPage and LastPage. First-page
references retain their original names. A later page N adds -pN before
.zst. The helper requires Linux prlimit and Python zstandard and leaves
existing references untouched.

To enforce all 1,250 first-page checks, pass the extra manifest directory
and its separate result shards. The verifier checks input digests across
both collections. Missing pages, duplicates and later pages cannot count
toward first-page coverage.

```sh
python "$scripts/verify-raster-results.py" results*.jsonl \
    --extra "$extra" --extra-shards "$extra"/results*.jsonl
```

#### Local 600 dpi results with packed transfer

An initial concurrent run with JVM and long-job tests lost Chromium
tabs after 439 results. It was discarded in full. A fresh run used two
browser processes for the original 1,000 files, followed by one process
for the additional 250. All 1,250 passed in Chromium Wasm with the same
two limits and nonblank condition. MAE, relative error and output ink
mass matched the previous run on every input. Mean RGB MAE was 0.084336%,
maximum MAE 1.359064%, maximum relative error 15.215363%. Peak sampled
process tree PSS was 542.5 MiB including comparison. Parallelism differs
from the older three-shard run.

The separate JS and Wasm runs used the following cases. Input numbers
are zero-based manifest indices. Page numbers start at one.

| Corpus | Input | Selected pages |
| --- | ---: | --- |
| Original | 160 | 1, 82, 164 |
| Original | 165 | 1, 37, 74 |
| Original | 195 | 1, 26, 52 |
| Original | 352 | 1, 3, 5 |
| Original | 703 | 1, 2, 4 |
| Additional | 0 | 1, 2, 10, 50, 151, 300 |

Each runtime passed 20 of the 21 checks. Additional input 0 page 2
was entirely white in Ghostscript and both renderers, with zero absolute
error. It fails the nonblank gate and has no defined relative ink error.
The reporter now emits null for that ratio. All 21 selected pages had
matching MAE in the two runtimes. This is a sample, not a whole-job scan.

A separate cold run of input 195 page 26 spent 38.563 s in JS and
3.276 s in Wasm opening the document and executing through the target
page. Rendering and delivering all strips took 0.200 s in JS and 0.574 s
in Wasm. The runner reports these phases as openMs and bandMs.

For the paired 40-page sample (indices 0 through 975 in steps of 25),
fresh Chromium Wasm processes ran serially in baseline, packed, packed,
baseline order. The baseline uses 1412f3d8 with AFP 2e1b94dc. Both
versions populated a typed destination with 192-row strips. All 160
checks passed with identical quality metrics per input.

| Metric across two runs per build | Baseline | Packed |
| --- | ---: | ---: |
| Total measured time | 47.528 s | 33.240 s |
| Open and execute | 3.455 s | 3.155 s |
| Render strips and transfer | 44.073 s | 30.084 s |
| Pooled median per page | 245.80 ms | 192.75 ms |
| Maximum sampled Chromium tree PSS | 549.0 MiB | 524.8 MiB |

Total time fell by 30.1% and strip rendering plus transfer by 31.7%.
Summed over both repetitions, 36 of 40 pages improved in total time.
The sample is too small to extrapolate the speedup to the full corpus.


### Forward page navigation

Use one interpreter per live input on the JVM. The caller owns the stream.
`Interpreter.openPages(stream)` returns an AutoCloseable cursor with
strictly increasing, one-based `advanceTo(number)` requests. Use
`advanceOrNull(number)` to distinguish exhaustion from an interpreter
failure. Consume each result before advancing. Close both resources even
on cancellation. No list of previous pages or VM snapshots is kept.

The raw JS and Wasm modules manage one active job per worker.

```js
mod.openRasterJob(source, 120000000, 5100, 6600, 600)
try {
    for (const number of [1, 2, 2, 5, 3]) {
        const status = mod.selectRasterPage(number)
        // 0 starts from the beginning, 1 continues, 2 reuses the current page.
        for (let y = 0; y < 6600; y += 192)
            consume(mod.readRasterBand(5100, 6600, y, Math.min(192, 6600 - y)))
    }
} finally {
    mod.clearRasterPage()
}
```

Forward requests keep the lexer, dictionaries, stacks, filters and
remaining execution budget. A pause is possible only between top-level
objects. The operation containing showpage can run more code and raise
errors before returning. If it emits another page before returning,
the cursor delivers the selected page and closes. Check `canAdvance()`
in Java. The browser replays the source automatically when required.
A backward seek also replays from the start. Restarting creates a new
execution budget. Use a worker deadline to bound total interaction time.
Changing the fonts or CMYK table clears the job. `finishRasterJob()`
executes the trailer after a selection, returns false for extra output,
propagates interpreter errors and releases the job. For immediate
cancellation use `clearRasterPage()`.

#### Whole-document comparison

Use an isolated directory containing 72.tsv, files/ and cmyk21.bin.
The whole-document mode needs fresh reference paths and a new cases file.
It runs Ghostscript once per input with the same fixed device and
antialiasing as the selected-page test, without forcing a final showpage.
It counts complete RGB frames and writes their order to the cases file.

```sh
python "$scripts/reference-raster-pages.py" all.tsv --whole 352 703 450 195
for runtime in wasm js; do
    python "$scripts/check-raster-corpus.py" "$modules" --runtime "$runtime" \
        --base35 "$faces" --cmyk cmyk21.bin --cases all.tsv --complete > "$runtime.jsonl"
done
```

`--complete` requires consecutive pages starting at one, probes for excess
output and exits unsuccessfully on failed comparisons. For arbitrary
navigation traces use `--navigate` and compare against `--replay` with
the same tab lifetime. The timed interval includes opening and band
delivery. Reference transfer, comparison and the final EOF probe are excluded.
Use `--measure` with AFP tools on PYTHONPATH to sample the Chromium tree.

For the JVM, build the browser profile and compile scripts/WholeRaster600.java
against target/browser-build/classes and the TeaVM JSO jar. Pass the manifest
index, expected count, packed font file (same bytes as --fonts) and CMYK table.
Pipe decompressed RGB references in numeric page order to stdin. This runs
the same Java adapter directly, using readRasterBand instead of a JS sink.

#### Rechecking the reported memory increase

A previous 603.9 MiB peak was observed during the extra 250 inputs.
To repeat this comparison, use one fresh Chromium process per run,
the same comparison script, `--fonts urw --cmyk cmyk21.bin --measure`
and 192 rows. Keep the 250 extra files in manifest order. The following
ABBA run used Chromium 138 on Linux. Each process included reference
comparison. The sampler pauses 25 ms between process-tree scans.

| Order | Frozen Wasm build | Peak RSS MiB | Peak PSS MiB | Peak USS MiB |
| ---: | --- | ---: | ---: | ---: |
| 1 | Packed (56ddad5f) | 729.2 | 538.0 | 460.0 |
| 2 | Integrated (2f4e74fe) | 693.2 | 515.2 | 440.0 |
| 3 | Integrated (2f4e74fe) | 718.6 | 529.8 | 454.0 |
| 4 | Packed (56ddad5f) | 774.0 | 593.7 | 517.8 |

All four runs passed 250/250 with equal per-input MAE, relative error
and output ink mass. Mean peak PSS was 565.85 MiB for packed and
522.50 MiB for integrated. The old build alone varied by 55.7 MiB.
These samples do not reproduce a systematic increase. They cannot
explain the original peak or establish a memory saving. Browser heap,
Wasm data, reference buffers and shared mappings contribute to these
process measurements. Host load varied. The timed sums for the same
packed binary ranged from 52.7 to 106.6 seconds.

#### Complete document results

Ghostscript 10.05.1 produced 5, 4, 22 and 52 pages for original inputs
352, 703, 450 and 195. All are dvips jobs. This sample exercises fixed
Letter and A4 media. Each browser runtime used a fresh tab per document,
31 URW faces, 192-row strips and the sampled CMYK table. The JVM used
one process per document with a 224 MiB heap limit. Limits remained
2% normalized RGB MAE, 20% relative ink error and nonzero output ink.

Each runtime passed 83/83 pages, including the end probes. There were
four starts and 79 forward continuations per runtime. All 83 triples
of normalized MAE, relative error and output ink mass matched across
runtimes. Maximum errors were 0.441179% and 12.815342% respectively.
Matching aggregate metrics alone cannot prove pixel identity.

| Runtime | Open s | Bands s | Peak process tree PSS MiB |
| --- | ---: | ---: | ---: |
| JVM, portable Java adapter | 6.816 | 25.515 | 179.9 |
| Chromium JS | 76.257 | 29.927 | 464.2 |
| Chromium Wasm | 103.500 | 44.170 | 455.1 |

Both browser rows use `--old-space-mib 256`, which sets V8's old-space
limit, not a process memory limit. The JVM used a separate process per
file and the peak is the maximum of those four peaks. Timings are local
samples with varying host load and different band APIs.

An earlier uncapped JS run lost a tab on input 195 page 14 under host
memory pressure. The capped run restarted from page one of the first
document with more memory available on the host. The cause of the crash
is unresolved. An earlier uncapped Wasm run passed all pages with
500.2 MiB peak PSS and a 250.267 s timed sum. Two brief diagnostic
probes overlapped that run. Use the same host load and V8 flags for
further comparisons.

For a separate navigation test, use original input 450 with requests
1, 17, 18, 19, 20, 21, 22. Start a fresh browser for each row below
with default V8 settings. Both paths use one tab and the same packed
transfer. All 28 comparisons passed with matching per-page metrics.

| Mode | Selection s | Selection + bands s | Peak PSS MiB |
| --- | ---: | ---: | ---: |
| Wasm replay | 1.274 | 4.843 | 419.8 |
| Wasm navigate | 0.403 | 3.959 | 432.3 |
| JS navigate | 0.833 | 2.719 | 408.2 |
| JS replay | 3.214 | 4.903 | 441.9 |

The timed sum fell by 18.3% in Wasm and 44.5% in JS in this trace.
Wasm used 12.5 MiB more peak PSS with the live cursor. Results depend
on the document and access pattern. On input 195, individual forward
requests sometimes exceeded replay times under variable load. Isolating
selection by reading only one scanline on pages 1–6 gave a total
of 3.619 s for two forward runs and 9.207 s for two replay runs in
Wasm. That microbenchmark excludes job initialization on the forward
path and does not measure full-page delivery.

### One optional navigation checkpoint

`pinRasterPage(maxUnits)` keeps one page and transfers ownership of its
resumable cursor to the checkpoint. Call it after selecting the page
to revisit. It returns false for a closed cursor or a state over the
requested limit. The limit accepts 1 through 4,000,000 logical local
and global PostScript VM units. It is an admission check, not a byte
limit on graphics, fonts, the lexer, the rendered page or browser heap.
The source is shared. At most one extra interpreter state and one
additional page model are retained. The pin contains no output bands.

```js
mod.openRasterJob(source, 120000000, width, height, 600)
try {
    mod.selectRasterPage(17)
    const pinned = mod.pinRasterPage(4000000)
    mod.selectRasterPage(22)
    const status = mod.selectRasterPage(17)
    if (pinned && status !== 3) throw Error('Expected checkpoint')
    mod.selectRasterPage(18)
} finally {
    mod.clearRasterPage()
}
```

Status 3 means the checkpoint was consumed directly or used to advance
to a later page. The next forward selection after pinning must replay
from the beginning. On restore the pinned interpreter becomes the live
one. There are no shallow copies of mutable PostScript dictionaries,
filters or operand stacks. A successful new pin replaces the previous
one. Use `dropRasterCheckpoint()` to discard it. Clearing the job,
changing the font or CMYK configuration, or opening another job also
releases it. For one-way reading leave pinning off.

The ordinary API still caps the job at 120 million operations.
`openTrustedRasterJob` is an explicit opt-in for trusted local inputs
with a maximum of 600 million operations per execution. It retains the
existing input, image and device limits. Do not select this mode based
on metadata in an uploaded document. Keep the worker deadline and
cancellation policy outside the interpreter.

#### Reproduce the long-job checks

For the combined manifest append the extra 250 entries after the
original 1,000, with the same digest-addressed files directory. In a
fresh directory generate separate case lists. The Linux limit for a
whole Ghostscript job is now 3,600 CPU seconds. Individual selected
pages retain their previous limit.

```sh
python "$scripts/reference-raster-pages.py" mid.tsv --whole 165 160
python "$scripts/reference-raster-pages.py" long.tsv --whole 1000
python "$scripts/check-raster-corpus.py" "$modules" --fonts faces.bin \
    --cmyk cmyk21.bin --old-space-mib 256 --runtime wasm --complete \
    --cases long.tsv --trusted-job --budget 600000000 > long-wasm.jsonl
```

For the Java comparison compile WholeRaster600.java as described above.
For input 1000 set `-Dbenchmark.trusted=true` on the JVM. Pipe all
1,089 RGB frames to one JVM. For example, with Bash, zstd and a class
path CP including the compiled benchmark, browser classes and TeaVM JSO:

```bash
set -o pipefail
name=$(awk 'NR==1001 { print $1 }' 72.tsv)
prefix=gs98/600-${name#files/}
refs=("$prefix.zst")
for ((i=2; i<=1089; i++)); do refs+=("$prefix-p$i.zst"); done
zstd -qdc "${refs[@]}" | java -Xmx224m -Dbenchmark.trusted=true -cp "$CP" \
    WholeRaster600 1000 1089 faces.bin cmyk21.bin > j1000.jsonl
```

The long-job comparison exits nonzero for the exact white page.
Inspect its result after the process has finished. The verifier
checks the order against the reference manifest, input digests, pass
flags and aggregate metric equality across runs. It reports exact white
pairs separately and still returns nonzero. A missing row, extra page
or renderer error is a failure.

```sh
python "$scripts/verify-whole-raster.py" long.tsv j1000.jsonl long-wasm.jsonl
```

For an isolated interpreter recording, compile ProfileSelection.java
on the same class path. It targets the fixed 596 × 842 point device
used for original input 195. No reference transfer or bands are timed.

```sh
java -Xmx160m -XX:ActiveProcessorCount=1 \
    -XX:StartFlightRecording=filename=selection.jfr,settings=profile,dumponexit=true \
    -cp "$CP" ProfileSelection "$(awk 'NR==196{print $1}' 72.tsv)" faces.bin cmyk21.bin 52 5
jfr view hot-methods selection.jfr
jfr view allocation-by-site selection.jfr
```

### Navigation and Ghostscript measurements, 27 December 2026

The first-page test used a single Chromium 138 Wasm process per corpus,
31 packed URW faces, the 21-point CMYK table, 192-row bands and
`--old-space-mib 256`. Input digests were checked across both sets.
The earlier parallel attempt lost browser tabs and was discarded.
The fresh serial run passed **1,250/1,250** with zero execution errors.
Maximum normalized RGB MAE was 1.359064% and maximum relative error
15.215363%. Median timed delivery was 122.75 ms and p95 was 1,247.80 ms.
Peak PSS was 580.1 MiB for the first 1,000 and 604.7 MiB for the extra
250. The latter is close to the previously reported 603.9 MiB. This
observation warrants tracking. It does not isolate a cause or demonstrate
an accumulating leak. No checkpoint is created by the first-page path.

#### Effect of a single pin

Use a two-column cases file for index 450 with pages 17, 22, 17, 18, 19.
Run `--navigate` with and without `--pin-after 1`. Each runtime used four
fresh Chromium processes in plain, pinned, pinned, plain order with
the same memory settings and images. Each of the 40 page comparisons
passed. The return to page 17 restored the interpreter on each pinned
run and page 18 continued from that state. Values are two-run means.

| Runtime | Pin | Return selection ms | Return with bands ms | Entire trace ms | Peak PSS MiB |
| --- | --- | ---: | ---: | ---: | ---: |
| JS | Off | 465.70 | 755.05 | 2589.75 | 426.40 |
| JS | On | 0.15 | 257.35 | 2610.10 | 429.25 |
| Wasm | Off | 175.25 | 701.10 | 3233.45 | 429.35 |
| Wasm | On | 0.05 | 535.85 | 3201.60 | 432.45 |

Selection values near zero are at browser timer resolution.
The pin moves work to the first forward request. The round-trip
time changed by less than 1% in both runtimes. This is a latency
trade-off for an explicit bookmark. It is not a throughput improvement.

#### Profiling input 195

In the JFR capture of the full JVM test, WholeRaster600.main accounted
for 69.06% of execution samples, including the comparison loop. Array
copy and BandReader.read accounted for 45.70% and 45.62% of sampled
allocation pressure respectively. This harness reads a binary RGBA
String. The browser uses a packed sink. Do not extrapolate the allocation
profile to that sink.

With raster delivery and comparison removed, five 52-page passes on
one JVM took 2673, 2360, 2138, 2067 and 1947 ms for selection. Of 805
execution samples, 201 (24.97%) landed in IdentityHashMap.containsKey,
often during object access checks. protectedOperator and runProcedure
accounted for 9.81% and 6.71%. Preserve per-object access semantics
and invalidation on restore when evaluating any cache here.

| 52-page job | Selection s | Raster and transfer s | Timed sum s |
| --- | ---: | ---: | ---: |
| JVM with JFR | 2.756 | 13.305 | 16.062 |
| JS | 71.216 | 12.353 | 83.569 |
| Wasm GC | 97.065 | 26.584 | 123.650 |

The largest difference on this job was in interpretation. Both browser
paths also use the same packed pixel protocol, but the JS build was
faster transferring these bands. Browser runs overlapped other document
checks. These samples do not establish which runtime is faster on an
idle machine or identify a specific V8 optimization failure.

See [input and output contracts](input-output-roadmap.md) for the shared
job lifecycle, capabilities, resource limits and semantic boundaries.

#### Results for all seven jobs

Ghostscript 10.05.1 emitted 1,410 pages. Original indices 352, 703,
450, 195, 165 and 160 emitted 5, 4, 22, 52, 74 and 164 pages
respectively. All 321 passed in each runtime. Extra index zero
(combined index 1000) is one 1,089-page document. Page 300 is an
intermediate position in that job. Its first 300 pages scored 299/300.

| Full 1,089-page job | Strict passes | Exact blank pairs | Other failures | Peak PSS MiB |
| --- | ---: | ---: | ---: | ---: |
| JVM | 1,088 | 1 | 0 | 209.3 |
| Chromium Wasm | 1,088 | 1 | 0 | 429.8 |
| Chromium JS, three segments | 1,088 | 1 | 0 | 474.1 |

Page two had zero reference ink, zero output ink and zero MAE.
It fails the existing nonblank condition. Each runtime scored
1,409/1,410. All 1,410 triples of MAE, relative error and output ink
mass matched across runtimes. Maximum errors were 0.441179% and
12.815342%. The seven jobs are a subset of the first-page corpus.

The JVM and the successful Wasm run each executed the long document
in one pass. An earlier concurrent Wasm start crashed on page one.
A JS tab crashed on page 397 with a 256 MiB V8 old-space cap. With
512 MiB and per-page memory tracing, completed JS ranges were 1–313,
314–342 and 343–1089. A first attempt to resume at 314 also lost its
tab. Each resumed run replayed the program from the beginning and the
last range verified EOF. This earlier JS result covered every page in segments. The later
[continuous run](#continuous-javascript-run) also verified uninterrupted navigation.

To reproduce a suffix, append `--resume-at 343 --trace-memory` to the
trusted full-job command using the original cases file. Use
`--runtime js --old-space-mib 512` for the diagnostic JS settings.
Preserve failed attempts separately. Concatenate only completed rows
in page order, never substitute a different runtime or drop a failed
pixel comparison, and audit the combined result with verify-whole-raster.py.

In the last JS segment median browser tree PSS was 346.75 MiB on its
first 100 pages and 263.53 MiB on its last 100. Median Chromium
performance.memory.usedJSHeapSize was 52.47 and 52.99 MiB. These
snapshots show no sustained rise in this segment. The host OOM counter
increased during a failed attempt. It cannot identify the victim.
The cause of the tab failures remains unresolved.

Timed selection plus band delivery across all seven jobs totalled
283.104 s on the JVM, 988.177 s in Wasm and 1095.021 s in JS.
These are sums for completed comparisons, including restart costs
on the selected JS ranges. They exclude failed attempts and comparison
time. Jobs overlapped and some runs included profiling. Use them as
diagnostics, not as controlled throughput rankings.

### Comparing a complete job without a page cache

For trusted inputs, `--ppm-stdin` reads concatenated RGB24 P6 frames
from Ghostscript. It requires a complete cases manifest beginning at
page one, rejects a truncated or surplus frame, and cannot be combined
with `--resume-at`. No 600 dpi reference files are needed on disk. The
following command uses the combined manifest and long.tsv described
above. Keep the two process exit codes and verify page counts and
input hashes. The reference is white on page two, so the existing
nonblank gate deliberately reports one failure.

```bash
set -o pipefail
file=$(awk 'NR==1001 { print $1 }' 72.tsv)
echo "$(basename "$file")  $file" | sha256sum -c - || exit 1
gs -q -dSAFER -dBATCH -dNOPAUSE -dFIXEDMEDIA -dNumRenderingThreads=1 \
    -sDEVICE=ppmraw -dGraphicsAlphaBits=4 -dTextAlphaBits=4 -r600 -g5100x6600 \
    -sOutputFile=- -sstdout=%stderr -c '0 0 translate' -f "$file" | \
python "$scripts/check-raster-corpus.py" "$modules" --fonts faces.bin \
    --cmyk cmyk21.bin --trace-memory --old-space-mib 256 --runtime js \
    --cases long.tsv --complete --trusted-job --budget 600000000 \
    --ppm-stdin > long-js.jsonl
echo "${PIPESTATUS[@]}"
```

This changes reference delivery in the test harness. The actual
browser still receives the full RGB payload and renders every strip.
For comparisons between builds use the same host load, V8 flags and
transport. A stable process peak alone does not establish a leak-free
implementation.

### Continuous JavaScript run

The shared-jobs build processed all 1,089 pages of combined index 1000
at 600 dpi in one Chromium JS tab. One start, 1,088 forward resumes,
and successful end-of-document checks on both sides. A separate Node 24
run used the same generated ES module. All per-page MAE, relative error
and ink mass values matched the earlier JVM and Wasm runs. These are
aggregate page metrics, not pixel hashes. The maximum absolute RGB error
averaged over one page was 0.10888% and the maximum relative ink error
was 3.83514%. Both runs scored **1,088/1,089**. Page two remained an
exact white pair. Preserve the nonzero comparison exit status.

| 600 dpi JS | Sampled peak PSS MiB | Selection s | Raster and transfer s |
| --- | ---: | ---: | ---: |
| Chromium process tree | 298.0 | 79.935 | 970.964 |
| Node process | 194.8 | 37.956 | 690.724 |

Time sums exclude reference comparisons. Harnesses and VM flags differ.
The median Chromium tree PSS was 248.31 MiB on the first 100 pages and
165.28 MiB on the last 100. Median JS heap was 43.24 and 45.72 MiB.
Median Node RSS rose from 156.58 to 195.80 MiB. RSS includes allocator
and runtime memory. These samples cannot identify retained objects.
An earlier 256 MiB browser run lost the tab on page 1,022 and a 144 MiB
attempt on page two. The host OOM counter increased during each. The
successful test reused an RGBA buffer across pages and used compact V8
settings. Host pressure also varied. No individual change can be credited
with the difference from those failed attempts.

Run from the combined corpus directory with the source and font files
described above. For multiple jobs the generator verifies the page
count for each input before advancing. Check both pipeline exit codes.
Only the large trusted job needs the increased instruction allowance.

```bash
set -o pipefail
python "$scripts/reference-raster-pages.py" long.tsv --ppm-stdout | \
python "$scripts/check-raster-corpus.py" "$modules" --fonts faces.bin \
    --cmyk cmyk21.bin --trace-memory --old-space-mib 192 --compact-v8 \
    --runtime js --cases long.tsv --complete --trusted-job \
    --budget 600000000 --ppm-stdin > continuous-js.jsonl
echo "${PIPESTATUS[@]}"
python "$scripts/reference-raster-pages.py" long.tsv --ppm-stdout | \
node --max-old-space-size=150 --max-semi-space-size=4 \
    "$scripts/check-streamed-job.mjs" "$modules/postscript.js" long.tsv > node.jsonl
echo "${PIPESTATUS[@]}"
python "$scripts/verify-whole-raster.py" --continuous long.tsv \
    continuous-js.jsonl node.jsonl
```

The Node helper accepts one trusted job with an origin of zero on
a little-endian host. It checks every packed band, the input digest, the
page sequence and both end markers. The continuity auditor additionally
rejects results with mid-document restarts. It rejects the historical
three-part file at page 314. The new browser harness reuses its RGBA
buffer per document. The optional compact V8 mode configures 4 MiB
semi-spaces and V8's optimize-for-size flag. It does not change rendering
resolution, input budgets, or acceptance thresholds.

### Controlled memory and backward navigation

The recorded 600 dpi rerun passed **1,250/1,250**
first pages in Chromium Wasm. The original 1,000 documents and the
additional 250 ran serially with `--compact-v8 --old-space-mib 192`.
Median selection plus delivery was 126.90 ms and p95 was 1,325.20 ms.
Sampled peak browser PSS was 445.7 and 467.4 MiB respectively. All
per-page error and ink metrics matched the previous run. Thresholds
were unchanged. This test exercises the raw first-page path.

The typed browser wrapper can save the current interpreter just before
a backward request would discard it. It keeps at most one extra cursor
and one page. No clone is made. A forward jump to or beyond the saved
position consumes the cursor. A job that cannot safely resume or exceeds
the allowance falls back to replay. The default allowance is zero.

For a reproducible round trip use case index 450 with requests 17, 22,
17, 22, 21, 22. Start four fresh Chromium processes per runtime in A B B A
order with `--navigate --gc-snapshots --compact-v8 --old-space-mib 192`
and `--history-units 0` for A or `--history-units 4000000` for B.
Use the same fonts, CMYK table, cached Ghostscript frames and input.
The harness collects garbage outside each timed interval and records
the reported heap before and after collection. Do not mix these samples
with uninstrumented throughput results. All 48 full-page comparisons
passed and matched across both modes and runtimes.

| Runtime and mode | Median return to 22 ms | Mean selection sum ms | Mean selection plus bands ms | Peak browser PSS MiB, two runs |
| --- | ---: | ---: | ---: | --- |
| JS A | 78.70 | 2911.25 | 4757.10 | 268.3, 262.3 |
| JS B | 0.25 | 2773.00 | 4674.05 | 270.0, 262.4 |
| Wasm A | 23.85 | 1064.75 | 4062.95 | 259.0, 257.3 |
| Wasm B | 0.25 | 1031.95 | 4290.90 | 295.8, 289.3 |

These are four return requests per condition. Saved returns used status 3
and unsaved returns used status 1. The two backward requests still paid
the cost of interpreter restart. Mean heap used after GC on those two
requests rose from 11.71 to 12.26 MiB for JS and 14.02 to 14.51 MiB
for Wasm. Total Wasm time including raster delivery increased. Use the
option for return latency when memory permits. No general throughput
improvement is established.

#### Separating retained data and resident memory

Run each diagnostic on combined index 1000 in a separate Node 24 process.
The device, input, 192-row buffer and V8 flags are constant. Selection
alone covers every page. The two rendering controls both deliver 100
full pages. One repeats the first page, the other advances. They differ
in page content and interpreter work. No reference transfer is involved.
The profiler requests two collections at each sample outside any timing.

```bash
for mode in select repeat render; do
    count=100
    if [ "$mode" = select ]; then count=1089; fi
    node --expose-gc --max-old-space-size=150 --max-semi-space-size=4 \
        "$scripts/profile-raster-memory.mjs" "$modules/postscript.js" \
        "$mode" "$count" > "profile-$mode.jsonl"
done
```

| Mode | RSS MiB 1 → 100 | Used heap MiB 1 → 100 | Heap after close MiB | Array buffers after close MiB |
| --- | --- | --- | ---: | ---: |
| Select | 126.56 → 150.86 | 19.60 → 23.03 | 16.30 | 18.81 |
| Repeat | 120.02 → 120.39 | 20.15 → 20.94 | 17.20 | 18.80 |
| Render | 121.18 → 168.57 | 20.12 → 24.34 | 16.47 | 18.80 |

After selecting page 1,089, RSS was 163.23 MiB and the used heap was
21.54 MiB. Array buffers fell from 28.13 to 18.81 MiB after close.
The inputs, font data and test buffer remain live. RSS stayed at
153.19 MiB. Repeated pixel transfer alone did not reproduce the rise.
These samples show no monotonic accumulation of live JS page models.
Allocator retention, runtime code and native allocations require
separate profiling. No specific allocator or leak can be inferred from RSS.

### Full rerun of the seven documents

The measured build completed all seven jobs against freshly streamed
Ghostscript RGB24 output in Chromium JS and Node 24. Each document
started once and resumed through its last page. For the six shorter jobs
(indices 352, 703, 450, 195, 165, 160), run each with its own complete
cases file and a fresh process. Use the same pipeline as for index 1000
with the ordinary browser budget, compact V8, 128 MiB old space and no
memory instrumentation. All 321 pages passed. Two earlier instrumented
attempts lost the tab in document 195 on pages 12 and 22 during host
memory pressure. Failed attempts were kept separate from complete runs.

Combining the six with index 1000 yields 1,409/1,410 strict passes in
each fresh JS run. The only rejection was the matching white pair.
The continuity auditor found zero different page metric triples against
the earlier JVM and Chromium Wasm results. Those two full-document
baselines were reused. The new 1,250-document Wasm run covers first
pages only. These populations overlap and must not be added together.

## Shared SVG output

The dedicated SVG renderer remains the default for specialized
PostScript operations. The shared renderer accepts the portable Page subset. A file can contain multiple
pages. Each callback receives one complete, independent SVG.

```java
var memory = new io.github.carstenartur.document.MemoryBudget(64L << 20);
var target = new io.github.carstenartur.document.svg.SvgTarget(memory,
    (number, svg) -> Files.writeString(directory.resolve("page-" + number + ".svg"), svg));
DocumentJob.run(PostScriptSource.stream(vm, input, 612, 792), target,
                DocumentJob.Limits.DEFAULT);
```

With a raw JavaScript module or Wasm exports from target/browser:

```js
const pages = mod.renderPortableSvg(source, 1000000, 612, 792, (number, svg) => {
  savePage(number, svg)
})
```

The callback runs synchronously. A retained SVG counts towards application
memory. The default 64 MiB reservation limit covers estimated output
payloads within the page. It does not cap the process. Use a worker.
The profile rejects print-only inks and unsupported gradients. Logical
text depends on available fonts. See the [portable SVG guide and regression check](https://github.com/carstenartur/afp/blob/84e8609c53a73300676b662baf589a6a6865a600/docs/document-jobs.md#portable-svg-pages).
