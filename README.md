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
CMYK output uses an unprofiled subtractive fallback, not an ICC conversion.
Predictors, external PostScript `file` access, DCT, other image types and
interpolation are not implemented. See [conformance](docs/CONFORMANCE.md).
