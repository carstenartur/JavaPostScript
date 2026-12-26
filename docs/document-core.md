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
strip at a time and discard partial output on failure. The page limit is
64 million pixels and the strip limit is four million. JVM callers can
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
python /path/to/scripts/check-raster-corpus.py /path/to/target/browser --fonts fonts > results.jsonl
```

Use the original 1,000-row 72.tsv manifest with point extents and the gs98
RGB references. The test subtracts the EPS origin and computes physical
dimensions from rounded-up pixel extents at 0.12 pt per pixel. Each of three
workers took every third entry with --start 0, 1 or 2 and --step 3.
The test supplied Liberation Sans, Serif and Mono under Helvetica, Times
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
