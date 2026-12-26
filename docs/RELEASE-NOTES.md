# JavaPostScript 0.1.0-alpha.1

This candidate targets Java 25 and modern browsers with JavaScript or
WebAssembly GC. It supports a documented subset of PostScript. Review
[conformance](CONFORMANCE.md) before using it for production print jobs.

The Maven artifact, PostScript version operator and npm package use the
same version. The offline consumer check exercises the version operator in
all three engines. No registry access is needed.

This build reuses one path per Java2D render, batches short FAST PNG
scanlines and reduces temporary allocations during VM restore. It also
shares ASCII hexadecimal digit decoding across input paths.

## Compatibility changes

- SVG raster images now feed the PNG compressor in blocks of up to 2048 pixels.
  This also applies to the browser builds.

- The opt-in FAST PNG profile streams straight ARGB images in bounded blocks.
  Encoded bytes and file sizes may change. The default profile is unchanged.

- The Java constructors for `ContinuousShading.Sampled` and `SampledGrid`
  reject unsupported precision, inconsistent dimensions or channel counts
  and truncated sample buffers with `IllegalArgumentException`. Extra trailing
  bytes are accepted. Patch rendering checks pixel limits before tessellation.

- Java2DRenderer.renderPages supports bounded parallel rendering with ordered
  delivery. RasterImage.copyArgb expands pixels into caller-provided storage.
  See [performance guidance](../PERFORMANCE.md) for memory limits.

- Streaming input now fills the lexer window directly. Token lookahead and raw
  image reads share a bounded buffer. DSC inspection skips allocating builders
  for non-comment body lines.
- Managed CMYK now preserves fractional Decode endpoints even for packed
  and 8-bit sources. Unmasked interleaved high-precision CMYK converts
  one pixel at a time.
- Type 1 eexec can read a PostScript string interval without copying the
  whole interval to text. Procedures compile on first execution.
- Type 1 eexec starts in read-only systemdict. Direct definitions there
  now fail with invalidaccess. Use an explicit writable dictionary.
  Both binary and hexadecimal inputs have positive rendering tests.
- Input can also come from a string, filter or virtual file. The lexer
  uses a sliding byte window for streamed tokens and raw image data.
- Writes into surviving strings persist across restore. This changes
  behavior for clients that relied on byte rollback. Array and dictionary
  changes in local VM still roll back.
- Executable string views retain their attribute, including through cvn.
  Unreadable strings are rejected by cvn.
- Packed image decoding shares row alignment across devices and custom
  color spaces. Managed CMYK preserves 12-bit precision until conversion.
  Rendered channels remain 8-bit.
- An offline consumer test checks the staged JAR and installed npm archive
  against one another using Java, JavaScript and Wasm GC.

See [performance measurements](../PERFORMANCE.md) for the EPS workloads
and [conformance](CONFORMANCE.md) for remaining implementation limits.

## Build evidence

Generate fresh evidence for each release following the [publication checklist](PUBLICATION.md).
Keep the evidence outside version control. Start with the generated
`target/rehearsal.md` and add the reviewed results and limitations. In `target/release-evidence.md`,
record the two SHA-256 values as Markdown rows, replacing HASH below with the
corresponding 64 lowercase hexadecimal digits.

    | Java JAR | `HASH` |
    | npm tarball | `HASH` |

Run `python3 scripts/check-release-evidence.py` and attach the reviewed
report to the matching release. Include tool versions, test results,
reference deviations and limitations. Rebuild and sign the final version.
