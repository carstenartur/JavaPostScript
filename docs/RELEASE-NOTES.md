# JavaPostScript pre-release review, 2026-12-26

This rehearsal covers the unsigned Java 0.1.0-SNAPSHOT and browser
0.1.0-alpha.1 packages based on PR #214. No registry release or public
source transition is implied. Rebuild and revalidate the final version.

## Compatibility changes

- Managed CMYK now preserves fractional Decode endpoints even for packed
  and 8-bit sources. Unmasked interleaved high-precision CMYK converts
  one pixel at a time. See the [decoder and dispatch experiments](../benchmarks/dispatch-and-ink.md).
- Type 1 eexec can read a PostScript string interval without copying the
  whole interval to text. Procedures compile on first execution.

- Type 1 eexec starts in read-only systemdict. Direct definitions there
  now fail with invalidaccess. Use an explicit writable dictionary.
  Both binary and hexadecimal inputs have positive rendering tests.
- Input can also come from a string, filter or virtual file. The lexer
  uses a sliding byte window for streamed tokens and raw image data.
- Writes into surviving strings persist across restore. This changes
  behavior for clients that relied on byte rollback. Array and dictionary
  changes in local VM still roll back. Ghostscript agreed on 64 string cases.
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

The [rehearsal](PUBLICATION.md#local-release-rehearsal) uses Temurin
25.0.5+8, Maven 3.9.11, TeaVM 0.17.1 and Node 24.24.0 on Linux.
Review SHA-256 values for the two runtime packages appear below. The staged
SHA256SUMS also covers the source and Javadoc JARs, POM and both CycloneDX
1.6 inventories. These digests identify this build only.

| Package | SHA-256 |
| --- | --- |
| Java JAR | `7cef4ca2492a1128e88a53e5e98f408365f0c2f013ac0e49866561d240359e44` |
| npm tarball | `4dbc5e846d0cb060a74b96f5006f6ef79e65637d47113dbe4eb83c73823a945b` |

Chromium 158 runs both JavaScript and Wasm GC against Ghostscript 10.05.1.
At 72 dpi, 53 of 55 small test cases matched the default reference exactly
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
veraPDF 1.30.4 accepted all 38 PDF/A-2b specimens and rejected the ordinary
PDF control. Two failed exports preserved the existing file. Validate each
production document individually. Consult the [known limits](CONFORMANCE.md)
for incomplete language, composite font, printer and color support.

Before publication, review the [historical uploads and access settings](PUBLICATION.md#before-changing-visibility)
and [browser notices](../browser/THIRD_PARTY_NOTICES.md). Preserve all
required notices and sign the final Maven artifacts.
