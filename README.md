# JavaPostScript

[![CI](https://github.com/carstenartur/JavaPostScript/actions/workflows/ci.yml/badge.svg)](https://github.com/carstenartur/JavaPostScript/actions/workflows/ci.yml)
[![Raster reference](https://github.com/carstenartur/JavaPostScript/actions/workflows/raster-reference.yml/badge.svg)](https://github.com/carstenartur/JavaPostScript/actions/workflows/raster-reference.yml)
[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![ORCID](https://img.shields.io/badge/ORCID-0009--0005--1047--6381-A6CE39)](https://orcid.org/0009-0005-1047-6381)
[![SBOM](https://img.shields.io/badge/SBOM-CycloneDX_1.6-blue)](docs/PUBLICATION.md#software-bills-of-materials)
[![Cite](https://img.shields.io/badge/Cite-CFF_1.2.0-blue)](CITATION.md)

Render EPS and PostScript in a Java application or a browser. JavaPostScript
interprets drawing commands into a shared page model. The desktop adapters
produce PNG, SVG and PDF. The optional JavaScript and WebAssembly GC builds
render SVG from the same Java interpreter.

**Experimental.** The interpreter supports a [documented subset](docs/CONFORMANCE.md)
of PostScript Levels 1–3. Test representative documents before relying on
text layout, print colors or exact geometry. Treat PostScript as executable input.

## Convert your first EPS

Use a JDK 25 installation and Maven 3.9 or later. Run from the repository root.
The JVM build needs no Ghostscript installation.

```sh
mvn -B verify
java -cp target/classes io.github.carstenartur.postscript.render.EpsRasterCli corpus/raster-operators.eps target/example.png
java -cp target/classes io.github.carstenartur.postscript.render.EpsPdfCli corpus/raster-operators.eps target/example.pdf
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

## Choose a guide

| Goal | Start here |
| --- | --- |
| Convert files, choose limits, diagnose a rendering problem | [User guide](docs/USER_GUIDE.md) |
| Select variable font axes | [Embedded fonts](docs/USER_GUIDE.md#variable-truetype-fonts) |
| Preview a process or spot plate | [Duplex and plates](docs/USER_GUIDE.md#duplex-and-vector-plates) |
| Use JavaScript, WebAssembly or a worker | [Browser guide](browser/README.md) |
| Review the unsigned packages | [Pre-release notes](docs/RELEASE-NOTES.md) and [publication checks](docs/PUBLICATION.md) |
| Check language support | [Compatibility](COMPATIBILITY.md) and [conformance](docs/CONFORMANCE.md) |
| Build, test or contribute | [Developer guide](DEVELOPMENT.md), [architecture](ARCHITECTURE.md) and [contributing](CONTRIBUTING.md) |
| Reproduce measurements | [Benchmarks](BENCHMARKS.md) and [performance](PERFORMANCE.md) |
| Review input isolation or report a security issue | [Security](SECURITY.md) |

## Licensing

Original source is under the [MIT License](LICENSE). Browser bundles include
third-party runtime code. Keep the [notices](browser/THIRD_PARTY_NOTICES.md)
with the generated files. See [provenance](CLEANROOM.md) and the
[distribution checklist](docs/PUBLICATION.md) for what each artifact includes.
