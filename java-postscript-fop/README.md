# EPS to PDF with Apache FOP

This optional, third-party converter targets Apache FOP 2.12 and JDK 25.
It registers an XML Graphics Commons ImageConverter through META-INF/services.
FOP supplies Batik and XML Graphics Commons. The thin Maven plugin depends on
the interpreter and shared Document Core modules. The `standalone`
classifier includes these dependencies for a dedicated FOP installation.

## Use with a binary distribution

Use a dedicated process for trusted documents only. For the Unix launcher,
point FOP at the directory containing the fop launcher, build and lib.
Set PLUGIN to the absolute path of the downloaded or locally built JAR.

```sh
export JAVA_HOME=/path/to/jdk-25
FOP=/path/to/fop-2.12/fop
PLUGIN=/path/to/java-postscript-fop-0.1.0-alpha.6.jar
CLASSPATH="$PLUGIN" "$FOP/fop" -fo document.fo -pdf document.pdf
```

Use a regular fo:external-graphic referencing a textual EPS with a DSC
bounding box. No wrapper, configuration changes or Java registration needed.
Alternatively put the plugin in a dedicated distribution's lib directory.
Removing the JAR from the class path and restarting disables discovery.
In an embedded application the provider is visible to all factories using
that class loader. Keep it off shared class paths serving untrusted jobs.

## Build and verify

From the repository root at this revision, with Maven 3.9+ and JDK 25:

```sh
mvn clean install
mvn -f java-postscript-fop/pom.xml clean verify
PLUGIN="$PWD/java-postscript-fop/target/java-postscript-fop-0.1.0-alpha.6-standalone.jar"
python3 java-postscript-fop/check_cli.py "$FOP/fop" "$PLUGIN"
```

The first command installs the interpreter locally. The independent module
does not require JavaPostScript on Maven Central. Use the standalone JAR. The optional CLI checks require Linux,
Python 3 and PyMuPDF with assertions enabled. They generate synthetic
fixtures in temporary directories, inspect PDF paths, pixels and image
objects and check the missing-provider, invalid-program and limit cases.

## A one-page publication from three real figures

[The sample layout](publication/publication.fo) places a Cassandra Collective
mark, a Matplotlib chart and a VisiCutR curve beside searchable captions.
It uses ordinary XSL-FO external graphics. [The Java example](publication/java/io/github/carstenartur/postscript/fop/Publication.java)
passes this local template to FOP and collects error events. A page with a
missing graphic can otherwise look like a successful export.

Start in the repository root with the interpreter installed as above.
Use the shared EPS cases directory. The following table identifies the
exact inputs relative to that directory.

| Input | Upstream file |
| --- | --- |
| `cassandra/cassandra-mark-on-light.eps` | [Cassandra Collective mark with TIFF preview](https://github.com/Cassandra-Collective/.github/blob/69d045d62ae767916e6de346d4491c9e9c340db4/brand/eps/cassandra-mark-on-light.eps) |
| `science/type3.eps` | [Matplotlib Type 3 plot from WasmTeX](https://github.com/corca-ai/wasmtex/blob/1e9267bf2b724dac810e40ce43fb4e666d1bdbb1/packages/eps-converter/test/fixtures/type3.eps) |
| `visicut/import_eps_curves.eps` | [VisiCutR curve import example](https://github.com/dbambus/VisiCutR/blob/b9a5cfff86bfe5ee3a986417c88d0881e1efcbb9/tests/java_parity/import_eps_curves/drawing.eps) |

```sh
mvn -B -ntp -f java-postscript-fop/pom.xml \
  -Deps.cases="$PWD/target/eps-cases" -Dtest=PublicationTest test
```

The `eps.cases` property enables the example and its test-only PDFBox
dependency. The example reads local files. It checks each complete EPS
against a 1,000,000-byte limit and validates its section ranges before
FOP preloads the graphic. Only the PostScript program goes to FOP.

Open `java-postscript-fop/target/publication/publication.pdf` or its
144 dpi preview `publication.png`. The output directory also contains
`publication.fo` and the three extracted EPS programs for local replay.
The [test](publication/java/io/github/carstenartur/postscript/fop/PublicationTest.java)
checks for a single page, extractable caption text, inline PDF curves
and visible marks in each figure area. These three inputs should produce
no image objects. Keep the inputs and derived files local unless you
have permission to redistribute them.

## Limits

PostScript is executable. The converter reads at most 1,000,001 bytes to
enforce a decimal 1 MB limit and creates a new interpreter for each graphic.
It caps execution at one million steps and dimensions at 14,400 points per
axis. It rejects generated SVG over 16 million characters before DOM parsing.
The latter check occurs after rendering. These checks do not bound FOP's
preloading, peak memory, total job work or elapsed time. Follow
[the security guidance](../SECURITY.md) for process isolation and external
deadlines. FOP can log an error and return a PDF with the image missing,
even with a successful exit code. Check error events and output.

The conversion path is RAW_EPS to SVG DOM to Batik. Paths can remain paths,
glyphs can become outlines, shadings may be rasterized and original bitmap
content remains raster. This is a PostScript subset, not a prepress color
workflow. Only the PDF route has been validated here.
