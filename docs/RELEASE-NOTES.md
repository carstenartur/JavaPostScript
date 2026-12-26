# JavaPostScript pre-release review, 2026-12-26

This rehearsal covers the unsigned Java 0.1.0-SNAPSHOT and browser
0.1.0-alpha.1 packages after PR #212. No registry release or public
source transition is implied. Rebuild and revalidate the final version.

## Compatibility changes

- Operator dispatch now uses 18 groups with shared job state and counters.
- Type 1 eexec accepts binary and ASCII hex streams. Use a streaming entry
  point. The synthetic binary definition checks transport in both portable
  backends. Ghostscript rejects its definition of x with invalidaccess.
  It is outside the 45 direct raster comparisons.
- Radix notation works in source, token, cvi and cvr. Numeric conversions
  consume the first token of strings. The 105 base-conversion comparisons
  against Ghostscript passed.
- Global procedures survive local restore. Local references remain forbidden
  in global procedures.
- Uncolored tiling patterns retain their underlying color components.
  DeviceCMYK tiles can preserve process inks and overprint in ordinary PDF.
- Big-endian 16-bit image samples are accepted as an extension. Profiled
  CMYK conversion precedes 8-bit output rounding.

See [performance measurements](../PERFORMANCE.md) for the EPS workloads
and [conformance](CONFORMANCE.md) for remaining implementation limits.

## Build evidence

The [rehearsal](PUBLICATION.md#local-release-rehearsal) uses Temurin
25.0.5+8, Maven 3.9.11, TeaVM 0.17.1 and Node 24.24.0 on Linux.
Review SHA-256 values for the two runtime packages appear below. The staged
SHA256SUMS also covers the source and Javadoc JARs, POM and both CycloneDX
1.6 inventories. These digests identify this build only.

| Package | SHA-256 |
| --- | --- |
| Java JAR | `1ebe92ce2983cea225640ac666752cb8e7d3d8c547d0b45092fb5e7be4028caf` |
| npm tarball | `fc25d4aca5e56b2526050ab3ddbe0a2934d1c64df5666fd170917b1ea616ef62` |

Chromium 158 runs both JavaScript and Wasm GC against Ghostscript 10.05.1.
At 72 dpi, 43 of 45 small test cases matched the default reference exactly
in each engine, including four using the sampled CMYK table.
The black CMYK stencil matched Ghostscript's unprofiled FastColor output.
The default profile produced identical coverage with RGB (35, 31, 32)
where the unprofiled browser output was (0, 0, 0). The interpolated mask
differed by up to 115 channel levels from the hard edge in Ghostscript.
Both engines stayed within one level of the calculated bilinear ramp.
Selecting nearest coverage matched the reference exactly for the same input.

The five EPS documents used retained test inputs from artifact 17894227006 and local Liberation Sans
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
veraPDF 1.30.4 accepted all 32 PDF/A-2b specimens and rejected the ordinary
PDF control. Two failed exports preserved the existing file. Validate each
production document individually. Consult the [known limits](CONFORMANCE.md)
for incomplete language, composite font, printer and color support.

Before publication, review the [historical uploads and access settings](PUBLICATION.md#before-changing-visibility)
and [browser notices](../browser/THIRD_PARTY_NOTICES.md). Preserve all
required notices and sign the final Maven artifacts.
