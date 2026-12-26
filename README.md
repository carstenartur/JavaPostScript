# JavaPostScript
### PNG compression profiles

The EPS raster CLI accepts `-Dpostscript.pngProfile=DEFAULT|COMPACT|BALANCED|FAST|UNCOMPRESSED`. All profiles are lossless. DEFAULT preserves the existing ImageIO behavior; FAST uses compression quality 0.9, BALANCED 0.75, COMPACT 0.0, and UNCOMPRESSED 1.0. Compression quality controls encoding effort, not pixel fidelity. Java applications can use `PngOutput.write(image, path, profile)`. Faster profiles may produce larger files. See [compression study](benchmarks/png-document-2026-12-25.md).

### Bounded file input and image decoding

`EpsReader.readStreaming(Path)` inspects textual DSC in a first pass and interprets
raw bytes in a second pass without retaining the entire source. Keep the input
file unchanged during both passes. `Interpreter.executeStreaming(InputStream)`
and `renderStreaming(InputStream)` accept caller-owned byte streams. For multiple
pages use `renderPagesStreaming(InputStream, Consumer<Page>)` to receive each
completed page synchronously instead of retaining all pages.

Read-only filters support `ASCIIHexDecode`, `ASCII85Decode`, `RunLengthDecode`,
`FlateDecode` and `LZWDecode` (including `EarlyChange` 0 or 1). Supported sources
are strings, `currentfile` and other decoding filters. `image` and `imagemask`
accept ImageType 1 dictionaries; `colorimage` supports interleaved or per-channel
DeviceGray/RGB/CMYK data. Only the simple device color spaces are supported;
CMYK uses an unprofiled subtractive fallback by default. Flate and LZW support
TIFF horizontal differencing and PNG row predictors with bounded row buffers.
An optional DCT provider (Java ImageIO in the desktop CLI) decodes bounded
8-bit grayscale, three-component and four-component CMYK/YCCK JPEG streams,
including progressive JPEG. Adobe APP14 color transform is respected for four
components; decoded ink polarity is preserved for the image Decode array.
Other image types, arbitrary PostScript host filesystem access and
image interpolation remain unsupported. See [conformance](docs/CONFORMANCE.md).

### PDF output and color management

The PDF adapter writes vector paths, clipping, strokes and raster images
(including image masks) to PDF 1.4, without an external PDF library. Text uses
glyph outlines rather than embedded PDF fonts. EPS bounds are taken from DSC;
multi-page PostScript uses an explicit uniform viewport in points.

```sh
java -cp target/java-postscript-0.1.0-SNAPSHOT.jar io.github.carstenartur.postscript.render.EpsPdfCli input.eps output.pdf
java -cp target/java-postscript-0.1.0-SNAPSHOT.jar io.github.carstenartur.postscript.render.PsPdfCli input.ps output.pdf 595 842
```

Java callers can use `PdfRenderer.render(page, viewport)`, or open a streaming
`PdfRenderer.Document`, add pages and call `finish()`. The caller owns the
output stream. Output bytes and PDF object counts are limited. For color-managed
CMYK input, pass a host-selected profile using
`-Dpostscript.cmykProfile=/path/to/profile.icc` before the Java CLI class name.
DeviceCMYK path and image colors are converted to display RGB consistently;
the PostScript file cannot select a host path. This is input-profile conversion,
not PDF/X, output-intent or separation-preserving output.


### Extended language and portable builds

The current operator inventory registers every previously listed name, including
resource lookup/registration, stop/stopped, logical VM accounting, additional
read/write/token operators, page devices, clippath, tiling patterns and shfill.
Registration is not full operator conformance. See [the limitations and
verification inventory](docs/CONFORMANCE.md).

- Virtual files: construct a `VirtualFileSystem` with an explicit input map and
  output-name allowlist, and pass it to the interpreter. Names do not resolve
  to host paths. Output is bounded; explicitly close or flush an output file
  before reading it from the host.
- Composite Type 0 FMapType 2/4/5 (nested) and root 3/8 and host-decoded Type 42 TrueType outlines
  support show, stringwidth and filled charpath, including nested descendants
  in these mappings. A portable unhinted provider handles glyf and OpenType CFF1 outlines and
  explicit TTC face selection (/FontIndex extension).
- PageSize / NumCopies / Orientation, colored and uncolored tiling fills, and Type 1–7
  shadings are implemented, including 1/2-dimensional sampled and calculator
  functions, Type 4/5 Gouraud meshes and Type 6/7 Coons/tensor patches.
  Gray/RGB/CMYK use native PDF shading (explicit ICC profiles when available)
  and bounded analytic/tessellated raster output for SVG/Java2D.
  Pattern masks, pattern strokes and approximate strokepath are supported
  with desktop or bounded approximate portable geometry.
- The [browser/npm package](browser/README.md) compiles the same portable
  interpreter to both JavaScript and WebAssembly GC using an optional Maven
  profile. Desktop-only services are not implicitly available in the browser.
