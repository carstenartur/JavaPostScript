# Shared library build and PDF export

This development branch uses the MIT document-core snapshot from the
[AFP development branch](https://github.com/carstenartur/afp/tree/dev/streaming-baseline/document-core).
Use JDK 25 with sibling checkouts. Install the dependency before building
JavaPostScript in a clean environment, including CI. The snapshot is unpublished.

```sh
mvn -f ../afp/document-core/pom.xml install
mvn verify
mvn -Pbrowser -DskipTests package
python scripts/check-vector-pdf.py target/browser/postscript.js "$ICC" verapdf
python scripts/check-vector-pdf.py target/browser/postscript.wasm "$ICC" verapdf
```

The Python checks need Playwright, Chromium and a trusted sRGB display profile.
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
This entry point retains interpreted pages. Images up to one million pixels
use straight ARGB with an optional soft mask. Interpolation is rejected for
archival output. Axial and radial DeviceRGB shading with a unit domain and
linear Type 2 function stays vector. Meshes, stencil clips, duplex and
print-specific inks require the native renderer. Run the module in a worker
and validate archival results. The npm convenience wrapper still exposes SVG.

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

### 99.5% acceptance check

The new default for the comparison script is 192 rows. The prepared page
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
