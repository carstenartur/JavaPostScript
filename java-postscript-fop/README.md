# EPS to PDF with Apache FOP

This optional, third-party converter targets Apache FOP 2.12 and JDK 25.
It registers an XML Graphics Commons ImageConverter through META-INF/services.
FOP supplies Batik and XML Graphics Commons. The plugin JAR includes the
MIT-licensed JavaPostScript interpreter. Do not add a second interpreter JAR.

## Use with a binary distribution

Use a dedicated process for trusted documents only. For the Unix launcher,
point FOP at the directory containing the fop launcher, build and lib.
Set PLUGIN to the absolute path of the downloaded or locally built JAR.

```sh
export JAVA_HOME=/path/to/jdk-25
FOP=/path/to/fop-2.12/fop
PLUGIN=/path/to/java-postscript-fop-0.1.0-alpha.5.jar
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
PLUGIN="$PWD/java-postscript-fop/target/java-postscript-fop-0.1.0-alpha.5.jar"
python3 java-postscript-fop/check_cli.py "$FOP/fop" "$PLUGIN"
```

The first command installs the interpreter locally. The independent module
does not require JavaPostScript on Maven Central. Use the packaged JAR,
not the original- prefixed file. The optional CLI checks require Linux,
Python 3 and PyMuPDF with assertions enabled. They generate synthetic
fixtures in temporary directories, inspect PDF paths, pixels and image
objects and check the missing-provider, invalid-program and limit cases.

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
