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
Pass the remaining height for the final partial strip. Each call parses
the source again and returns only the requested RGBA rows. Process one
strip at a time and discard partial output on failure. The page limit is
64 million pixels and the strip limit is four million. JVM callers can
reuse one PostScriptPage with RasterPage.renderBands.

Set RASTER_GS=1 for the optional Ghostscript comparison in
scripts/check-vector-pdf.py. It covers nine combinations of caps and joins
on 600 dpi pages with dashed curves. RASTER_600=1 adds a 4,960 × 7,016
strip timing for one rule including source interpretation. Run both against
the JavaScript and Wasm builds. Use a matching document-core build.

PortableTrueType and CffOutline use the shared font primitives. The host decoder
delegates JPEG and CCITT to the desktop package. The portable provider handles
bounded Group 4 strips and JPEG. The JVM polygon path keeps PostScript clip and
stroke eligibility in this repository and delegates scan conversion to the library.
