# JavaPostScript pre-release review, 2026-12-26

This rehearsal covers the unsigned Java 0.1.0-SNAPSHOT and browser
0.1.0-alpha.1 packages after PR #210. No registry release or public
source transition is implied. Rebuild and revalidate the final version.

## Compatibility changes

- CIDFontType 2 can read glyph identifiers across CIDMap string boundaries.
- Streaming input and token respect binary format zero. Restore resets
  packing, global allocation and binary format. The random sequence survives
  restore and matches Ghostscript in 36 differential cases.
- ImageType 3 can interpolate mask coverage and color independently.
- Browser callers can supply a [CMYK table](../browser/README.md#supply-a-cmyk-display-table)
  sampled from their own profiles. Off-grid colors are approximate.

- Named Type 1 seac glyphs can combine a base and accent. Packed array views
  preserve type and identity. Repeated binary names share payload bytes.
- Streaming filters support CloseSource for virtual input and filter chains.
  Row masks can span multiple data rows.
- Native CMYK and spot stencils use one-bit image masks in ordinary PDF.
- Type 0 fonts can route one to four bytes through FMapType 6 SubsVector
  intervals to byte-oriented descendants.
- The binary writer uses indexed representations for 226 system names.
  Use tag zero when sending sequences to a Ghostscript interpreter.
- Ordinary PDF preserves raw DeviceCMYK image samples and overprint.
  Viewers can render these differently from earlier RGB approximations.
  The sRGB PDF/A-2b path still converts image colors.
- PageOffset affects the default transform, including after initgraphics.
- Row-interleaved ImageType 3 masks can supply multiple packed mask rows
  before each data row. The common output grid must fit the image budget.
- Procedure writes can change upcoming instructions during the same call.

## Build evidence

The [rehearsal](PUBLICATION.md#local-release-rehearsal) uses Temurin
25.0.5+8, Maven 3.9.11, TeaVM 0.17.1 and Node 24.24.0 on Linux.
Review SHA-256 values for the two runtime packages appear below. The staged
SHA256SUMS also covers the source and Javadoc JARs, POM and both CycloneDX
1.6 inventories. These digests identify this build only.

| Package | SHA-256 |
| --- | --- |
| Java JAR | `f0824573bf23ffbed34912d24566f2b4d6ba6c9d3d4bdac729f0ae1e1aed5ba3` |
| npm tarball | `71a25d16ae3adc3a84e956fa2a3c34131db2ba0c657bddab0d700d28fa99f232` |

Chromium 158 runs both JavaScript and Wasm GC against Ghostscript 10.05.1.
At 72 dpi, 34 of 36 small programs matched the default reference exactly
in each engine, including four using the sampled CMYK table.
The black CMYK stencil matched Ghostscript's unprofiled FastColor output.
The default profile produced identical coverage with RGB (35, 31, 32)
where the unprofiled browser output was (0, 0, 0). The interpolated mask
differed by up to 115 channel levels from the hard edge in Ghostscript.
Both browser engines stayed within one level of the calculated bilinear ramp.

The five EPS documents used
retained test inputs from artifact 17894227006 and local Liberation Sans
and Serif substitutions. The same normalized RGB mean absolute errors
were measured for both browser engines.

| EPS input | Error | Ceiling |
| --- | ---: | ---: |
| Gnuplot | 0.013714 | 0.015 |
| Graphviz | 0.014756 | 0.025 |
| Inkscape | 0.006759 | 0.010 |
| Matplotlib | 0.008100 | 0.010 |
| dvips | 0.018885 | 0.020 |

The JVM checks cover a bytewise comparison of all four process channels
after PDF conversion and Ghostscript decoding of 904 indexed name records.
In a separate tiffsep check, all four process plates and the Varnish plate
matched the input stencil pixel for pixel.
veraPDF 1.30.4 accepted all 24 PDF/A-2b specimens and rejected the ordinary
PDF control. Two failed exports preserved the existing file. Validate each
production document individually. Consult the [known limits](CONFORMANCE.md)
for incomplete language, composite font, printer and color support.

Before publication, review the [historical uploads and access settings](PUBLICATION.md#before-changing-visibility)
and [browser notices](../browser/THIRD_PARTY_NOTICES.md). Preserve all
required notices and sign the final Maven artifacts.
