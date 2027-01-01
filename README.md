# JavaPostScript

**Interpret PostScript and EPS in Java 25, JavaScript and WebAssembly**

Render pages to PNG, SVG or PDF, inspect drawing operations in the debugger
or import EPS through ImageIO and Apache FOP. JavaPostScript shares the
[Document Core](https://github.com/carstenartur/document-core) page model
with [AFP for Java](https://github.com/carstenartur/afp) for applications
that process multiple print formats.

[Performance dashboard](https://github.com/carstenartur/JavaPostScript/tree/performance-data) · [JMH warnings and methodology](benchmarks/performance/README.md)

[Portable SVG comparison at 600 dpi](docs/svg-comparison.md) · [Shared document jobs](docs/document-core.md) · [License](#license)

[![CI](https://github.com/carstenartur/JavaPostScript/actions/workflows/ci.yml/badge.svg)](https://github.com/carstenartur/JavaPostScript/actions/workflows/ci.yml)
[![Raster reference](https://github.com/carstenartur/JavaPostScript/actions/workflows/raster-reference.yml/badge.svg)](https://github.com/carstenartur/JavaPostScript/actions/workflows/raster-reference.yml)
[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![SBOM](https://img.shields.io/badge/SBOM-CycloneDX_1.6-blue)](docs/PUBLICATION.md#software-bills-of-materials)
[![Project DOI](https://img.shields.io/badge/DOI-10.5281%2Fzenodo.25680025-blue)](https://doi.org/10.5281/zenodo.25680025)
[![Cite](https://img.shields.io/badge/Cite-CFF_1.2.0-blue)](CITATION.md)

The JVM and browser builds use the same Java interpreter. The browser
build supports SVG, raster navigation and EPS-to-PDF conversion. See the [API guide](docs/USER_GUIDE.md)
for multi-page documents and the [browser examples](browser/README.md)
for workers and fonts.

> **AI-assisted development.** Carsten Hammer directs the project and
> approves releases. OpenAI ChatGPT and Codex have contributed extensively
> to architecture, implementation, testing, performance analysis and
> documentation. See [how AI is used](AI-DEVELOPMENT.md).
>
> JavaPostScript is an independent Java implementation. We use published
> specifications and compare rendered output with Ghostscript. See
> [implementation provenance](CLEANROOM.md) and the
> [CIDFont review](docs/CID-PROVENANCE.md).

## Versions and downloads

AFP, JavaPostScript and Document Core share the same release number. The next target is **0.1.0**. Development builds use `-SNAPSHOT`. Download links below identify previously published builds. [Release process](docs/maven-central.md)

**Previous release [0.1.0-alpha.6](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.6).**

**Current source tree.** JavaPostScript implements a substantial subset of
PostScript Levels 1–3. The [profiles](COMPATIBILITY.md#select-a-language-profile)
are experimental. This table describes the [review matrix](conformance/README.md),
not the features shipped in alpha.6 or a certification by Adobe.

| LanguageLevel | Verified in the reviewed scope | Device feature unavailable | Open |
| --- | ---: | ---: | ---: |
| 1 | 262 | 0 | 1 |
| 2 | 392 | 1 | 1 |
| 3 | 442 | 2 | 3 |

The [reference check](conformance/level12.md) confirms all 229 Level 1
bindings and all 342 cumulative Level 2 bindings. Each level still needs
an independent human review. Two further [open Level 3 requirements](conformance/remaining.md)
concern [Chameleon](conformance/chameleon.md). A host can supply a reader.
No Adobe Type 14 binary decoder ships here. Complete conformance across
the JVM, JavaScript and WebAssembly remains the [version 1.0 goal](conformance/README.md).

Test representative documents for text layout, color and geometry.
PostScript is executable input. [Isolate untrusted jobs](SECURITY.md).

**New in alpha.6** · [DOS EPS and previews](docs/USER_GUIDE.md#eps-programs-and-previews) ·
[30 external fixtures](integration/eps/README.md) ·
[EPS to PDF for npm](browser/README.md#convert-eps-to-pdf) ·
[GlyphTeX and REANA](examples/eps/README.md) ·
[Apache FOP publication](java-postscript-fop/README.md) ·
[VS Code debugger](vscode/README.md) ·
[Fiji and ImageJ](fiji/README.md). The Fiji update site supports Java 21 and uses explicit import commands.

[Open Print jobs](https://carstenartur.github.io/JavaPostScript/jobs.html)
to search printed text, compare complete jobs, review duplex sheets,
locate traces of color and estimate ink and costs. The
[batch review guide](docs/print-analysis.md#review-a-batch-in-the-viewer)
covers layout variations, resources and timings. The [Java API and CLI](docs/print-analysis.md)
also compare entire PS and AFP jobs and report native PostScript ink plates.
See [profiling and graphical breakpoints](demo/PROFILING.md) for tracing
a drawing back to the program.

[Open the browser playground](https://carstenartur.github.io/JavaPostScript/) to edit
highlighted PostScript and download the SVG. Open a trusted local PS or EPS
file (up to 256 KiB of program text, including DOS EPS with a separate
preview in a container up to 16 MiB) or select **Stack lab**. Enable **Debug**, place
the caret on `mul`, press **F9** or click **Breakpoint**, then **Continue**.
Open **Step details** and step through multiplication to see two distinct
`12` operands become `144`. Follow a definition, watch a dictionary write
or inspect shared array storage. **Shift+F1** opens operator help with optional
Java links. Use **Language** to check a target level and **Run Levels 1–3**
to execute trusted input in all three profiles. See [the walkthrough](demo/README.md#follow-a-value)
and [debugging from Eclipse or a terminal](examples/debugger/README.md)
for the current source build.
Use **Format** and **Check syntax** for editor assistance. Enable **Inspect
drawings**, render and select a mark to trace the responsible operator,
browse overlaps or debug that occurrence.
On a phone, tap **Show source** below the preview to see the selected
instruction.

Enable **Profile** and select **Profile lab** to follow a memory peak to
its source, inspect font substitutions and compare two renders. **Pin baseline**,
edit the line width and render again to see the changed pixels and work per line.
[Profiling guide](demo/README.md#profile-a-program) ·
[Playground guide](demo/README.md) ·
[Java inspection example](docs/USER_GUIDE.md#trace-a-drawing-to-its-source).

The [current source build](DEVELOPMENT.md) uses thin Maven artifacts
and [Document Core BOM 0.1.0 from Maven Central](https://central.sonatype.com/artifact/io.github.carstenartur/document-bom/0.1.0). The alpha.6 downloads below
retain their original packaging.

## Use the standalone JAR

Install a Java 25 runtime and download
[JavaPostScript-0.1.0-alpha.6.zip](https://github.com/carstenartur/JavaPostScript/releases/download/v0.1.0-alpha.6/JavaPostScript-0.1.0-alpha.6.zip).
Extract it into a new directory. From that directory, run the following
commands in a POSIX shell with a trusted EPS file that has a bounding box.

```sh
sha256sum -c SHA256SUMS
java -cp java-postscript-0.1.0-alpha.6.jar io.github.carstenartur.postscript.render.EpsRasterCli input.eps output.png
```

The ZIP includes the standalone JAR, both plugin JARs, Maven POM, sources,
Javadoc, npm archive and four CycloneDX inventories. For [local Maven installation](docs/USER_GUIDE.md#local-maven-installation),
use the bundled POM. This alpha has not been published to Maven Central.

## Install optional Java plugins without Maven Central

Download just the JAR you need from the [GitHub release](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.6).
Both include the interpreter and require JDK 25. Verify the SHA-256 digest
against SHA256SUMS. Install only in processes that handle trusted input.
Discovery enables execution of PostScript in existing applications.

- [ImageIO JAR](https://github.com/carstenartur/JavaPostScript/releases/download/v0.1.0-alpha.6/java-postscript-imageio-0.1.0-alpha.6.jar)
  — put it on the class path for ImageIO.read. For Fiji use the [dedicated bundle](fiji/README.md). See the [ImageIO guide](java-postscript-imageio/README.md).
- [FOP JAR](https://github.com/carstenartur/JavaPostScript/releases/download/v0.1.0-alpha.6/java-postscript-fop-0.1.0-alpha.6.jar)
  — add to the FOP 2.12 class path for vector EPS output. See the
  [FOP guide](java-postscript-fop/README.md). Use matching versions together.

For Maven or Gradle, see the [tested consumer example](examples/plugin-consumer/README.md).
The [GitHub Maven repository](https://github.com/carstenartur/JavaPostScript/tree/maven-repository)
provides both plugins under `io.github.carstenartur` at version `0.1.0-alpha.5`.

## Install the browser package

```sh
npm install --save-exact @carstenhammer/java-postscript@0.1.0-alpha.6
```

```js
import { renderSvg } from '@carstenhammer/java-postscript';

const svg = renderSvg('0 .4 .8 setrgbcolor 5 5 90 40 rectfill',
                      { width: 100, height: 50, budget: 100000 });
```

The [npm package](https://www.npmjs.com/package/@carstenhammer/java-postscript)
requires Node.js 22 or later for Node use. Use `@carstenhammer/java-postscript@alpha`
to follow the alpha channel. An unversioned installation follows `latest`.
The [browser guide](browser/README.md) covers the typed API and worker entry point.

## Convert your first EPS

Use JDK 25 and Maven 3.9 or later. Run these commands in a POSIX shell
from a directory where you can clone the repository. Maven resolves the shared MIT
[Document Core modules](docs/document-core.md). Conversion needs neither
a sibling checkout nor a Ghostscript installation.

```sh
git clone https://github.com/carstenartur/JavaPostScript.git
cd JavaPostScript
mvn -B clean verify
CP="target/classes:$(cat target/core.cp)"
java -cp "$CP" io.github.carstenartur.postscript.render.EpsRasterCli corpus/raster-operators.eps target/example.png
java -cp "$CP" io.github.carstenartur.postscript.render.EpsPdfCli corpus/raster-operators.eps target/example.pdf
```

Open the 120 × 40 pixel PNG or the one-page PDF. Both show three raster
examples generated from the same small [EPS input](corpus/raster-operators.eps).

For [PDF/A-2b export and veraPDF validation](docs/USER_GUIDE.md#archive-output-on-the-jvm), supply a host-owned sRGB ICC profile. The JVM archive mode is opt-in.

## Render SVG in Java

```java
import io.github.carstenartur.postscript.render.PortableSvg;

String svg = PortableSvg.render("0 .4 .8 setrgbcolor 5 5 90 40 rectfill",
                                100_000, 0, 0, 100, 50);
```

The arguments after the program are the execution budget, viewport origin,
width and height in points. For binary input, preserve the original bytes
using the streaming API described in the [user guide](docs/USER_GUIDE.md).

## Choose a rendering path

| Target | Entry point | Important constraint |
| --- | --- | --- |
| JVM preview | EpsRasterCli or Java2DRenderer | Java2D is the default. POLYGON is an opt-in preview. |
| JVM document | PsPdfCli or PdfRenderer | PDF/A-2b requires a trusted sRGB profile and validation. |
| Browser or worker | [npm API](browser/README.md) | `renderSvg`, `openRasterDocument` and `convertEpsToPdf` support JavaScript and Wasm GC. |
| Shared SVG and low-level PDF | [Raw TeaVM exports](docs/document-core.md) | Separate from the typed npm API. |
| Portable document conversion | [Job lifecycle, capabilities and budgets](docs/document-core.md#portable-jobs) | AFP and JavaPostScript share the document-core page contract. |
| JVM with AFP | [Shared library build](DEVELOPMENT.md) | Use both thin JARs with one set of shared modules. |

## Rendering at 600 dpi

A 600 dpi A4 raster needs about 139 MB for one four-byte pixel surface.
Allow space for input data, decoded images, the page model and output.
Browser clients can consume [192-row strips](docs/document-core.md#packed-browser-delivery-and-selected-pages).
Opening page N still executes the document through page N.

The [JVM reference comparison](benchmarks/ps600/README.md) passed
**1,250 of 1,250 first pages** at 600 dpi. Of these, 302 matched every RGB
sample. The run used 35 host fonts, a sampled CMYK transform and recorded
page geometry. It covers this configuration and these inputs only. Both
images need visible ink, with mean absolute RGB error at most 2% and
absolute RGB difference at most 20% of reference ink.

The earlier [integration study](docs/document-core.md#pr-217-integration) compares
1,250 **first pages** in Chromium Wasm with Ghostscript. A pass requires
nonblank output, mean absolute RGB error at most 2% and relative ink error
at most 20%. The separate [continuous JS test](docs/document-core.md#continuous-javascript-run)
compares all 1,089 pages of one job with Ghostscript. Only the exact white
pair on page two fails the nonblank gate. See the
[performance notes](PERFORMANCE.md) for the separate JVM PNG study.

## Choose a guide

| Goal | Start here |
| --- | --- |
| Convert files, choose limits, diagnose a rendering problem | [User guide](docs/USER_GUIDE.md) |
| Select variable font axes | [Embedded fonts](docs/USER_GUIDE.md#variable-truetype-fonts) |
| Preview a process or spot plate | [Duplex and plates](docs/USER_GUIDE.md#duplex-and-vector-plates) |
| Use JavaScript, WebAssembly or a worker | [Browser guide](browser/README.md) |
| Review the unsigned packages | [Release notes](docs/RELEASE-NOTES.md) and [distribution guide](docs/PUBLICATION.md) |
| Check language support | [Compatibility](COMPATIBILITY.md) and [conformance](docs/CONFORMANCE.md) |
| Build, test or contribute | [Developer guide](DEVELOPMENT.md), [architecture](ARCHITECTURE.md) and [contributing](CONTRIBUTING.md) |
| Reproduce measurements | [Benchmarks](BENCHMARKS.md) and [performance](PERFORMANCE.md) |
| Review input isolation or report a security issue | [Security](SECURITY.md) |

## Citation

Hammer, Carsten. *JavaPostScript* [Software]. Zenodo.
[https://doi.org/10.5281/zenodo.25680025](https://doi.org/10.5281/zenodo.25680025)

The project DOI covers multiple versions. For reproducible results, see
the [alpha.6 citation and BibTeX example](CITATION.md#version-010-alpha6).

## Keywords

- **Formats and rendering** · PostScript, EPS, PNG, SVG, PDF, rasterization, document conversion
- **Java integrations** · Java, Maven, ImageIO, Apache FOP, ImageJ, Fiji
- **Browser and tools** · interpreter, debugger, TeaVM, JavaScript, WebAssembly

<a id="licensing"></a>

## License

The [MIT License](LICENSE) allows commercial use, modification and distribution
of the original source. Include the copyright and permission notices in all
copies or substantial portions of the software. The software comes without warranty.

Retain the
[command list and trademark notice](NOTICE). PostScript is a registered
trademark of Adobe. This project is independent of Adobe. Browser bundles include
third-party runtime code. Keep the [notices](browser/THIRD_PARTY_NOTICES.md)
with the generated files. See [provenance](CLEANROOM.md) and the
[distribution guide](docs/PUBLICATION.md) for what each artifact includes.
