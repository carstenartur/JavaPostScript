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
8-bit grayscale and three-component JPEG streams, including progressive JPEG.
Four-component JPEG, other image types, arbitrary PostScript file access and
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
