# JavaPostScript 0.1.0-alpha.6

## Changes since 0.1.0-alpha.5

- Read DOS EPS containers and inspect embedded previews independently of
  rendering. The [npm API](../browser/README.md#convert-eps-to-pdf) exposes
  EPS inspection and PDF conversion in JavaScript and Wasm, including worker
  support and optional host font mappings. No substitute fonts are bundled.
- Reduce memory use in EPS conversion and improve CMYK output. See the
  [interoperability measurements](../benchmarks/eps-interop/README.md)
  for the inputs and limits of the comparison.
- Use the [ImageJ and Fiji importer](../java-postscript-imageio/README.md)
  to estimate memory, choose a page or import a calibrated stack.
  The ImageIO and FOP plugins require Java 25. Open only trusted files.
- Explore the [playground](../demo/README.md) with formatting, diagnostics,
  drawing selection, execution profiles and links to paused exercises.
  The [VS Code debugger](../vscode/README.md) is a separate extension.
- The GitHub archive contains unsigned alpha artifacts. Verify SHA256SUMS
  after extraction. Install the matching npm build with
  `npm install --save-exact @carstenhammer/java-postscript@0.1.0-alpha.6`.
  This release does not publish to Maven Central.
- OpenAI Codex assisted with development, testing and release preparation.

## Previous release 0.1.0-alpha.5

## Changes since 0.1.0-alpha.4

- The [ImageIO reader](../java-postscript-imageio/README.md) handles textual
  EPS and multi-page PS. ImageJ users can install the same JAR as
  plugins/JavaPostScript_ImageIO.jar to import calibrated RGB stacks.
- The [FOP converter](../java-postscript-fop/README.md) preserves vector
  paths in PDF output with Apache FOP 2.12. The ImageIO reader omits
  application/postscript from its MIME registrations to preserve this route.
- The ZIP includes both self-contained plugin JARs, checksums and inventories.
  Each JAR also works as a direct download. No Maven Central setup is needed.
  Use JDK 25 and trusted documents only. Automatic discovery can execute
  PostScript. Read the [security guidance](../SECURITY.md).
- Install the matching JavaScript and Wasm package with
  `npm install --save-exact @carstenhammer/java-postscript@0.1.0-alpha.5`.
  It reports the new product version. JVM plugins are separate.
- OpenAI Codex assisted with development, testing and release preparation.

## Previous release 0.1.0-alpha.4

This alpha targets Java 25 and modern browsers with JavaScript or
WebAssembly GC. It supports a documented subset of PostScript. Review
[conformance](CONFORMANCE.md) before using it for production print jobs.

[Zenodo archive for v0.1.0-alpha.4](https://doi.org/10.5281/zenodo.25681621) · [Citation guide](../CITATION.md)

## Changes since 0.1.0-alpha.3

- Replaced the CIDFontType 0 data readers using Adobe Technical Note 5014.
  Hex `StartData` requires a final `>`, pads an odd last digit and rejects
  incorrect lengths and invalid characters. Check the decoded byte count
  if previously accepted input now fails. Use the CIDInit scope when
  defining the font. See the [input guide](USER_GUIDE.md).
- Validate all absolute SubrMap boundaries before extracting subroutines.
  The [CID provenance review](CID-PROVENANCE.md) explains the evidence,
  implementation decisions and limits.
- Document [AI-assisted development](../AI-DEVELOPMENT.md), the
  [implementation history](../CLEANROOM.md) and expectations for contributors.
- GitHub and npm use the same tested browser tarball. Install it with
  `npm install --save-exact @carstenhammer/java-postscript@0.1.0-alpha.4`.
  This release uses the npm `alpha` channel and skips Maven Central.
  PostScript `version` remains `0.1`. Use `systemdict /productversion get`
  for the build version.

## Also new for npm users since 0.1.0-alpha.2

- [Open local PS and EPS files](../demo/README.md) in the playground. Set
  multiple breakpoints, follow repeated calls and inspect every active
  procedure and dictionary. The debugger preserves call sites on errors.
- Java callers can pass multiple offsets to `Interpreter.debug`. The original
  overload remains available. The experimental `DebugFrame` record constructor
  now includes calls, scopes and a breakpoint-hit flag.

## Scope

- Standalone builds include the shared MIT document-core code. Applications
  combining AFP and JavaPostScript should use the [joint reactor](../DEVELOPMENT.md).
- Browser clients can try packed raster strips and vector PDF via the
  [raw exports](document-core.md). The npm wrapper exposes SVG. The
  experimental exports are outside its typed API.
- JVM previews can opt into polygon scan conversion and bounded surface
  reuse. FAST PNG can encode exact palettes and matches across adjacent
  rows. File sizes may increase on individual inputs.
- The [600 dpi corpus](document-core.md#pr-217-integration) covers first
  pages with fixed tolerances. Selected later pages are a separate sample.
  A blank reference cannot satisfy the nonblank gate. Input profiles and
  fonts remain the caller's responsibility.

## Compatibility changes introduced in 0.1.0-alpha.1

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
