# JavaPostScript ImageIO reader and ImageJ importer

Use JDK 25. Maven resolves the interpreter and MIT Document Core modules
transitively. For desktop use the `-standalone.jar` file includes them.
Ordinary ImageIO use requires no external executable, ImageJ or TwelveMonkeys.

**Only install in a process for trusted files.** ImageIO scans the class
path automatically. Adding this provider lets existing ImageIO.read calls
execute PostScript, even for files without a PS extension. Use external
isolation, a memory ceiling and a deadline for jobs from outside your
trust boundary. See [SECURITY.md](../SECURITY.md).

## Shared document settings

The [AFP ImageIO provider](https://github.com/carstenartur/afp/blob/main/docs/imageio.md)
and this reader accept the same
`io.github.carstenartur.document.desktop.DocumentReadParam`. Set the
resolution with `setDpi` (1–1200, default 72). Specify the source region and
subsampling in pixels at that resolution. The common Document Core checks
destination bounds before allocation. The existing `PostScriptReadParam`
inherits these settings and remains the default. Each format keeps its own
input limits and rendering engine. Use matching thin Maven dependencies when both
providers are installed in the same process.

## Java

For an isolated desktop host, put the standalone JAR on the application class path.
ImageIO.read(new File("drawing.eps")) reads the first page at 72 dpi.
For page selection and higher resolution use the reader directly:

```java
import io.github.carstenartur.postscript.imageio.PostScriptReadParam;
import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

class Example {
    public static void main(String[] args) throws IOException {
        try (var input = ImageIO.createImageInputStream(new File(args[0]))) {
            var readers = ImageIO.getImageReaders(input);
            while (readers.hasNext()) {
                var reader = readers.next();
                try {
                    if (!(reader.getDefaultReadParam() instanceof PostScriptReadParam param)) continue;
                    reader.setInput(input);
                    param.setDpi(600);
                    var page = reader.read(0, param);
                    ImageIO.write(page, "PNG", new File("page.png"));
                    return;
                } finally {
                    reader.dispose();
                }
            }
            throw new IOException("No JavaPostScript reader");
        }
    }
}
```

The reader recognizes textual %!PS, %! followed by a space and bare %!
headers. EPS requires the Adobe EPSF header and a DSC BoundingBox.
The alpha.6 reader recognizes DOS EPS containers and isolates their
PostScript section before reading DSC and rendering. The input limit covers
the whole file including the preview. During metadata scanning, marked DSC data
and binary sections are skipped. The interpreter still receives the
original bytes, including data consumed through currentfile. For PS, all pages use the document
HiResBoundingBox or BoundingBox, falling back
to US Letter (612 by 792 points). No per-page media switching is inferred.
The reader returns ARGB with transparent unpainted areas.

- getWidth and getHeight use 72 dpi. Source regions and subsampling use
  pixels at the requested dpi and are applied after rendering. Band
  selection is unsupported. Resolution accepts integer values from 1 to 1200.
- getImageMetadata(index) returns PostScriptMetadata. Its bounds() are in
  points. The standard javax_imageio_1.0 tree includes BoundingBox text.
  Inspection reads a bounded snapshot including any DSC trailer, without
  executing the program. getNumImages(false) returns -1 for unknown counts.
- With seekForwardOnly disabled, getNumImages(true) can execute the program
  to count pages when DSC has no count. Page indices start at zero. Each
  independent read replays earlier instructions up to the requested page.
- Caps are 8,000,000 input bytes, 2,000,000 interpreter steps per invocation,
  256 pages, 65,535 pixels per axis and 40 million pixels per raster.
  Embedded image limits are 4 million samples and 2 million pixels.
  Limits do not cap total heap, native buffers, caller allocations or
  elapsed time. Different pages can each consume their full step budget.

### Embedded previews in DOS EPS

Normal `read` and ImageJ imports always render the program at the requested
resolution. An embedded TIFF can be read independently without executing
PostScript. On a `PostScriptReader` with its input already set, check
`getNumThumbnails(0)` and call `readThumbnail(0, 0)` for that TIFF.
The decoder checks the dimensions before allocating the raster and limits
the first TIFF image to 2 million pixels and 65,535 pixels per axis.
A malformed preview can fail separately from rendering a valid program.

`getTiffPreview(0)` and `getWmfPreview(0)` return independent byte arrays,
empty if absent. WMF is available only as raw bytes. These APIs ship in
alpha.6. Tests generate their own DOS headers, programs
and TIFF images in memory under the project's MIT license.

## ImageJ 1.x and Fiji

For Fiji use the [Java 21 update site and examples](../fiji/README.md).
The current Fiji commands default to the outer print box, while ImageIO
prefers the high-resolution crop. Use `PostScriptImporter.openLarge(path, dpi, page)`
for an explicitly trusted single page that exceeds standard limits.
The separate Java 25 JAR below registers a global ImageIO provider.
Install only one version and only use the standalone JAR with trusted input.

The [desktop integration run](https://github.com/carstenartur/JavaPostScript/actions/runs/52285062456/job/161694389514)
loaded the plugin in Fiji with ImageJ2 2.18.0 and the ImageJ 1.54p legacy
UI on Java 25. It checked the stack, page selection, pixels and calibration.

1. Download the [alpha.6 ImageIO JAR](https://github.com/carstenartur/JavaPostScript/releases/download/v0.1.0-alpha.6/java-postscript-imageio-0.1.0-alpha.6.jar)
   or build the shaded JAR using the commands below.
2. Copy the JAR to `plugins/JavaPostScript_ImageIO.jar` under the ImageJ
   or Fiji installation. Keep the underscore for plugin discovery.
   Start the application with JDK 25. Check the actual running Java version
   if the launcher uses a bundled runtime. Fiji needs its ImageJ 1.x
   compatibility layer. ImageIO clients may discover this provider automatically.
3. Choose **File > Import > Trusted PostScript or EPS...**. Set a resolution
   from 1 to 1200 dpi and a page number. Leave **Page** at zero for the
   whole stack. Positive page numbers start at one. Selecting one page
   still executes instructions from earlier pages to preserve definitions.

The dialog recalculates the pixel dimensions and RGB storage estimate as
you edit the fields. It reads the document header and trailer without
running the program. With no declared page count the estimate covers
one page. The importer enforces the 40 million pixel stack limit during
execution too. For a large stack, select one page or lower the resolution.

An EPS with a 360 by 648 point bounding box at 600 dpi gives a calibrated
5 by 9 inch image with 3000 by 5400 pixels. ImageJ stores four bytes per
RGB pixel, or 64,800,000 bytes for that example (about 61.8 MiB).
This is only the retained pixel data. Allow more heap for the interpreter,
input, rendering buffers and ImageJ. The importer paints white behind the
marks and transfers each finished raster to ImageJ. The image's Info
property records format, resolution, page selection and source bounds.

For a macro that imports page two of a trusted document, use

```javascript
run("Trusted PostScript or EPS...", "open=[/data/plots.ps] resolution=600 page=2");
```

Java callers with ImageJ on the class path can inspect a file and import
without opening a dialog. `PostScriptImporter.open(path, dpi)` still
imports the entire stack. Each call opens its own input snapshot.

```java
var plan = PostScriptImporter.plan(path, 600, 2);
System.out.println(plan.width() + " x " + plan.height() + " / " + plan.stackBytes() + " bytes");
var image = PostScriptImporter.open(path, 600, 2);
```

For all pages, pass zero as the last argument. If the count is unknown,
`documentPages()` and the all-pages `stackBytes()` return -1. Use
`bytesPerPage()` for planning in that case.

## Apache FOP and TwelveMonkeys

Keep the separate [FOP converter](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.6)
for vector PDF output. Use matching interpreter versions when loading
both JARs. This reader advertises image/x-eps and image/x-ps. Registering
application/postscript would make XML Graphics Commons consider the raster
loader for EPS, bypassing the vector converter. Select ImageIO readers
by signature, suffix or format name. Installing only this reader does not
supply FOP's vector converter. Other third-party providers advertising
application/postscript may still affect FOP's loader selection.

## Build and regression checks

At the repository root with Maven 3.9+:

```sh
mvn clean install
cd java-postscript-imageio
mvn clean verify
JAR="$PWD/target/java-postscript-imageio-0.1.0-alpha.6-standalone.jar"
java -Xmx256m -Djava.awt.headless=true -cp "$JAR" integration/Standalone.java
python3 integration/check_fop.py "$FOP/fop" "$FOP_PLUGIN" "$JAR"
```

FOP points to the directory containing the FOP 2.12 Unix launcher.
FOP_PLUGIN is the converter JAR. Python 3 and PyMuPDF with assertions
enabled are required for PDF inspection. Extra JAR paths can follow the
reader argument. The script compares both class path orders to the
converter alone, counting paths and image objects and checking pixels
at 216 dpi. Fixtures are synthetic.

The headless tests cover a 3000 by 5400 DOS EPS render, physical
calibration, page selection, unknown counts and allocation limits. The
desktop smoke test runs both an all-pages and a single-page macro.
Set IJ to the absolute path of ij-1.54p.jar,
use a disposable plugin directory and a graphical display:

```sh
APP=$(mktemp -d)
mkdir "$APP/plugins"
cp "$JAR" "$APP/plugins/JavaPostScript_ImageIO.jar"
java -Duser.home="$APP" -Dplugins.dir="$APP" -cp "$IJ" integration/MenuTest.java "$PWD/integration/pages.ps"
```

Maven tests use ImageJ 1.54p and TwelveMonkeys JPEG and TIFF 3.15.3.
Neither dependency is bundled in the plugin. OpenAI Codex assisted
with implementation, synthetic fixtures, tests and documentation.

### Print device and CMYK preview

Fiji print imports now pass the actual output resolution, origin and size
to the interpreter. This affects operators such as transform, clippath and
device-positioned text. Single pages, eager stacks and virtual replay use
the same document-core polygon scan converter with Java2D fallback.

For calibrated CMYK conversion, point the JVM property
`-Dpostscript.previewTable=/absolute/path/grid.bin` at a local 21-point
RGB lookup table generated with [sample-cmyk.py](../scripts/sample-cmyk.py).
The plugin snapshots the 583,443 bytes before trusted import. An invalid
file fails the import. Omitting the property keeps the default conversion.
ImageIO and the isolated worker never consult that host path. No profile,
table or substitute font is included in the plugin.
