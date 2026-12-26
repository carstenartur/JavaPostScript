# JavaPostScript pre-release review, 2026-12-26

This rehearsal covers the unsigned Java 0.1.0-SNAPSHOT and browser
0.1.0-alpha.1 packages after PR #211. No registry release or public
source transition is implied. Rebuild and revalidate the final version.

## Compatibility changes

- CID composition indexes disjoint code ranges by width. Overlapping ranges
  preserve local overrides and ordinary mappings precede notdef fallback.
- At EOF, readhexstring discards an unpaired digit. A hex literal still
  pads that digit with zero. Empty readstring targets now raise rangecheck.
- Sampled CMYK conversion reads exact grid points directly. Off-grid colors
  remain approximate. Supply [local profiles](../browser/README.md#supply-a-cmyk-display-table)
  to compare against a managed reference.
- Restore reinstates user limits, cache thresholds, JobName and VM settings.
- Browser callers can set `maskSampling: "nearest"` for hard ImageType 3
  coverage without changing color sampling. The default honors Interpolate.
- Length accepts literal and executable names.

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
| Java JAR | `b1c495b25933edbe7ef38b31c815456d47ce44b47bfe68e3cb853f4916892ed9` |
| npm tarball | `03492e2ed744624416e686c243dd5e5193090b5e2e32a031886726f09c22f116` |

Chromium 158 runs both JavaScript and Wasm GC against Ghostscript 10.05.1.
At 72 dpi, 38 of 40 small test cases matched the default reference exactly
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
veraPDF 1.30.4 accepted all 27 PDF/A-2b specimens and rejected the ordinary
PDF control. Two failed exports preserved the existing file. Validate each
production document individually. Consult the [known limits](CONFORMANCE.md)
for incomplete language, composite font, printer and color support.

Before publication, review the [historical uploads and access settings](PUBLICATION.md#before-changing-visibility)
and [browser notices](../browser/THIRD_PARTY_NOTICES.md). Preserve all
required notices and sign the final Maven artifacts.
