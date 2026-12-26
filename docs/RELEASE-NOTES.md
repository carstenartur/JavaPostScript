# JavaPostScript pre-release review, 2026-12-26

This rehearsal covers the unsigned Java 0.1.0-SNAPSHOT and browser
0.1.0-alpha.1 packages after PR #208. No registry release or public
source transition is implied. Rebuild and revalidate the final version.

## Compatibility changes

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
| Java JAR | `d3e95113970e771aaee1e4a13f055111dea0feb401d8ebf6d347c2731dbd69cb` |
| npm tarball | `42559fe1f89c896052239497e6dfb8b1887ee1adf286adb3c6d9e464a6751ba8` |

Chromium 158 runs both JavaScript and Wasm GC against Ghostscript 10.05.1.
All 22 small programs matched at 72 dpi. The five EPS documents used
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
veraPDF 1.30.4 accepted all 17 PDF/A-2b specimens and rejected the ordinary
PDF control. Two failed exports preserved the existing file. Validate each
production document individually. Consult the [known limits](CONFORMANCE.md)
for incomplete language, composite font, printer and color support.

Before publication, review the [historical uploads and access settings](PUBLICATION.md#before-changing-visibility)
and [browser notices](../browser/THIRD_PARTY_NOTICES.md). Preserve all
required notices and sign the final Maven artifacts.
