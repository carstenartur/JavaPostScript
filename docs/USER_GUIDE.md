# Using JavaPostScript

Start with the [build and sample conversion](../README.md). Run the shell
examples from the repository root. Choose an output path you can overwrite.

After a [source build](../DEVELOPMENT.md), set the class path with
`CP="target/classes:$(cat target/core.cp)"` in a POSIX shell or
`$CP = "target/classes;" + (Get-Content -Raw target/core.cp).Trim()` in
PowerShell. With the historical alpha.6 ZIP, use the standalone JAR.

| Input | API or command | Bounds |
| --- | --- | --- |
| EPS with a DSC bounding box | EpsRasterCli or EpsPdfCli | Read from the file |
| Multi-page PostScript | PsPdfCli or renderPagesStreaming | Page device or explicit fallback in points |
| A program fragment | PortableSvg.render | Explicit viewport |
| Raw browser bytes | renderSvg with Uint8Array | Explicit viewport |
| Browser raster bands | [openRasterDocument and readBand](../browser/README.md#raster-navigation) | Device dimensions in pixels and dpi, one-based pages |
| Browser EPS conversion | [inspectEps and convertEpsToPdf](../browser/README.md#convert-eps-to-pdf) | DSC bounding box |

## EPS programs and previews

The EPS reader accepts plain DSC EPS and DOS EPS with an optional TIFF
or Windows metafile preview. Both EPS CLIs use the shared reader. Use
`EpsContainer.parse(bytes, limit)` to check a complete envelope and obtain
the offsets and lengths of `postScript()`, `tiff()` and `wmf()`. Extract an
independent preview with `section.copyOf(bytes)` when `section.present()`.
An offset from the interpreter is relative to the program. Add
`postScript().offset()` to locate the byte in the original file.

On disk, `EpsReader.readStreaming(path)` validates the directory and streams
only the program on both passes. Keep the path immutable until execution
finishes. The maximum input length applies to the whole file. For example,
specify `-Dpostscript.maxInputBytes=16777216` for a 16 MiB CLI limit.
Preview bytes cannot reach `currentfile`. The interpreter still requires
supported EPS syntax and rejects DSC BeginBinary and BeginData blocks.
Programs without DSC bounds belong in a PostScript API with explicit
dimensions.

The [npm helper](../browser/README.md#convert-eps-to-pdf)
uses the same directory and DSC parser. [ImageIO](../java-postscript-imageio/README.md)
decodes a TIFF thumbnail only on request and offers raw WMF bytes. Fiji
renders a fresh calibrated image at the requested DPI. The size estimate
covers retained RGB pixel arrays. Leave headroom for the runtime, the
interpreter and temporary images.

## Trace a drawing to its source

In the [playground](https://carstenartur.github.io/JavaPostScript/), choose
**Stack lab**, enable **Inspect drawings** and press **Render**. Select
the lower-left square. The same instruction paints all four squares, so
the occurrence number tells you which visit produced this one.
[See how to navigate on a phone, check syntax and debug the selected visit](../demo/README.md).

### Java 25 inspection example

Save the example as `Pick.java`. With the alpha.6 JAR or compiled
classes on the [class path](#using-javapostscript), run
`java -cp "$CP" Pick.java`.

```java
import io.github.carstenartur.postscript.InspectionSession;
import io.github.carstenartur.postscript.Interpreter;
import java.util.Set;

void main() {
    String ps = "/box { 0 0 5 5 rectfill } bind def 3 { box 10 0 translate } repeat";
    var vm = new Interpreter(100_000);
    var result = vm.inspect(ps, Integer.MAX_VALUE, 0, Set.of());
    if (result.frame().failure() != null) {
        throw new IllegalStateException(result.frame().failure());
    }

    var session = new InspectionSession(result);
    var hits = session.at(23, 3, 1.0);
    if (hits.isEmpty()) return;
    var origin = session.origin(hits.getFirst());
    System.out.println(origin.occurrence());  // 3
    System.out.println(session.from(origin.offset()));  // [0, 1, 2]

    var before = vm.debug(ps, origin.step(), -1);
    System.out.println(before.page().drawings().size());  // 2
}
```

The example translates by ten points after each five-point square. The
point (23, 3) lies inside the third square. `at(x, y, unitsPerPixel)` takes
page coordinates with positive Y upward and a positive scale for hairline
strokes. Convert screen coordinates using the actual displayed page
rectangle, excluding any letterboxing. Hits are zero-based indices ordered
front to back.

`from(offset)` takes the start of a token in the original Java string and
returns drawing indices in paint order. Use `session.selection(indices)`
for an overlay. It keeps the original clip and geometry. A generated
instruction may have offset −1. Check `origin.calls()` for a known caller.
Keep the session with its exact source revision and discard it after edits.
Queries reuse the retained page. A call to `debug` replays the program, so
time-dependent code can produce different results.

## Step a program

Use the current source build for this API. Each session belongs to one
document and one interpreter configuration. Reuse it for forward requests.
Pass offsets in the original Java string, including both characters of CRLF.

```java
import io.github.carstenartur.postscript.DebugSession;
import io.github.carstenartur.postscript.Interpreter;

class Step {
    public static void main(String[] args) {
        try (var session = new Interpreter(100000).debugger("12 12 exch mul")) {
            var swap = session.seek(DebugSession.Request.at(3));
            System.out.println(swap.trace().after().entries());
            var product = session.seek(DebugSession.Request.at(4));
            System.out.println(product.trace().after().entries().getFirst().parents());
            System.out.println(product.frame().stack());  // [144]
        }
    }
}
```

Step zero precedes execution. Check `frame().failure()` before continuing.
`frame().next()` and `trace().binding()` identify the next instruction,
while `trace().op()` and the two snapshots describe the last instruction.
`resumed()` reports reuse of a suspended execution. On the JVM a forward
step can continue inside a loop, handler, font, image or device callback.
Host services run on a virtual thread during live inspection. Avoid
thread-affine services and locks held by the client while it waits.
Use `portableDebugger(source)` for single-threaded inspection with the
[browser's callback coverage](../demo/README.md). Backward jumps, earlier
breakpoint windows and drawing or profiling requests can repeat host side
effects. `DebugSession.Request` takes an absolute target,
the first eligible stop step, source breakpoints, optional drawing and
profiling collectors, a watch and an optional maximum call depth. Set
`resumeFrom` to the current step plus one to skip the current breakpoint.
The [console example](../examples/debugger/README.md) shows how to combine
these options. Keep the session on one thread and close it when finished.

## Profile a replay

Save this example as `Profile.java` and run `java -cp "$CP" Profile.java`
with JDK 25 and the same class path as the inspection example.

```java
import io.github.carstenartur.postscript.ExecutionProfile;
import io.github.carstenartur.postscript.Interpreter;
import java.util.Set;

void main() {
    var vm = new Interpreter(100_000);
    String ps = "save\n1000 array pop\nrestore";
    var threshold = new ExecutionProfile.Condition(ExecutionProfile.Trigger.VM, "8000");
    var paused = vm.profile(ps, Integer.MAX_VALUE, 0, Set.of(), false, threshold);
    System.out.println(paused.frame().next());       // pop
    System.out.println(paused.memory().peakVm());    // 8032
    var end = vm.profile(ps, Integer.MAX_VALUE, paused.frame().step() + 1,
                         Set.of(), false, threshold);
    System.out.println(end.memory().localVm());      // 0
    end.lines().forEach(System.out::println);
}
```

The fifth argument enables optional drawing origins. Pass
`ExecutionProfile.Condition.NONE` to collect a report without a conditional
stop. Each call starts a fresh replay. Check `frame().failure()` for a partial
result, `frame().hit()` for a stop, and `truncated()` before comparing detailed
groups. [Interpret the units and limits](../demo/README.md#reading-a-profile).
Normal rendering creates no collector.

## Operate within limits

The desktop CLIs default to one million input bytes, steps, decoded samples
and input image pixels each. The PNG CLI separately limits the output canvas
to ten million pixels. Set JVM options before the class name, for example
`java -Dpostscript.maxSteps=2000000 -cp "$CP" io.github.carstenartur.postscript.render.EpsRasterCli corpus/raster-operators.eps target/example.png`.
Other knobs are `postscript.maxInputBytes`, `postscript.maxImageSamples`
and `postscript.maxImagePixels`. Raise limits only after checking the input.

If a page is blank, check the bounding box and the coordinate origin. For
`invalidfont`, check the encoding and embedded font data. For `undefined`,
reduce the program to the failing operator and check the [inventory](conformance.tsv).
For a truncated image, verify byte counts, scan-line padding and Decode arrays.
Discard partial output after a failed conversion. Run untrusted files in an
isolated process with a timeout and memory limits. See [security](../SECURITY.md).

## Number and procedure input

Write unsigned radix tokens with a decimal base from 2 through 36, as in
`16#FF` or `2#1010`. Use `neg` for negative results. String operands of
`cvi` and `cvr` use the first token. For example, `(8#12 rest) cvi` yields 10.
Procedures constructed in global allocation mode can survive local restore.
They cannot retain local composite objects.

Restore undoes local array and dictionary changes. It preserves byte
mutations in strings that existed at save time. Copy the original bytes
explicitly if they must survive a write. Views returned by getinterval
and search share backing storage and retain the executable attribute.
The cvn operator also preserves this attribute and requires read access.

## Binary resources

Use streaming execution for jobs that change setobjectformat during input.
Format zero treats bytes 128–159 as ordinary name characters. Compiling a
whole program in advance fixes token boundaries before the program runs.
At end of input, readhexstring discards a trailing single hex digit.
A literal such as `<A>` still pads the last digit to form byte A0.
Use a nonempty buffer with readstring. A zero-length buffer raises rangecheck.

For CIDFontType 2, CIDMap can hold a sequence of strings. Glyph IDs can
cross string boundaries within a GDBytes entry.

Use a streaming entry point for `currentfile` and CIDFont `StartData`.
Open the CIDInit procset and then the font dictionary. For Binary, put a
single ASCII space after `StartData`, then the exact payload. The scanner
also accepts a line break for compatibility. For Hex, count decoded bytes,
end the data with `>` and allow one trailing hex digit to supply the high
nibble of the final byte. For example, `(Hex) 2 StartData AB C>` yields
`AB C0`. The [CID reader](CID-PROVENANCE.md) rejects missing
terminators and extra digits.

The eexec operator accepts the current input, readable strings, filters
and virtual input files. Its initial dictionary is the read-only systemdict.
Use an explicit writable scope such as `userdict begin /x 42 def end`
in the font program for definitions that must be visible to the caller.
For Type 1 eexec, supply binary or ASCII hexadecimal data after the
separator. Four initial hex digits select hex input. This reads a PostScript
stream and does not unpack a PFB container. ReusableStreamDecode
buffers a bounded source for fileposition, setfileposition and resetfile.
SubFileDecode can delimit an embedded stream before buffering it.
Use `<< /CloseSource true >>` with a streaming decode filter to release an
upstream filter or virtual input when the outer filter closes. The default
keeps the upstream handle independent. A filter cannot own the main input
cursor or a writable virtual file.

Type 1 seac resolves base and accent names through StandardEncoding even
when the font uses a custom text encoding. The two components must be simple
glyphs in the same font. See the [accent example](../browser/seac-fixture.ps).
The same name lookup applies to legacy Type 2 accented endchar in
name-keyed CFF1 data loaded by FontSetInit. The parent supplies the advance.

## Polygon preview

Use the following JVM options with EpsRasterCli to try the experimental
scan converter for straight-edged artwork.

```text
-Dpostscript.strokeCoverage=PREVIEW -Dpostscript.scanConversion=POLYGON
```

Java callers can pass `Java2DRenderer.ScanConversion.POLYGON` as the fourth
constructor argument with `Java2DRenderer.StrokeCoverage.PREVIEW`. The
default remains `JAVA2D`. The polygon option uses quarter-pixel sampling for
eligible line segments and solid fills. It intersects up to eight nested
rectangles, triangles or convex quadrilaterals at pixel centres. Stencil
tiles and more complex clips stay with Java2D. Outside the compact preview
sampler, multiple contours share a winding sweep. Closed cubic fills can
use up to 64 vertices in total, with a flatness target of 1/16 device pixel
and at most eight subdivision levels. Text, unsupported paths and shapes
exceeding those limits use Java2D. Edge pixels can differ. This is most useful for
documents with many straight edges. Compare representative pages before
using it in a production workflow.

## SIMD output for raw RGB

On JDK 25, launch with `java --add-modules jdk.incubator.vector` before
the application arguments to enable SIMD conversion in
`Java2DRenderer.writeRgb`. The output is still uncompressed, top-down RGB
on white. Without the module the same JAR uses scalar conversion. Use
`-Dpostscript.scalarRgb=true` to force the scalar path for comparisons.
Short rows and the tail of each row use the scalar loop. This option is
independent of polygon rendering and does not change PNG or browser output.

The renderer reuses a bounded ARGB buffer across strips of one page. Glyph
outline reuse and active-edge processing retain the existing preview
coverage and geometry limits.

## PNG compression profiles

The EPS raster CLI accepts `-Dpostscript.pngProfile=DEFAULT|COMPACT|BALANCED|FAST|UNCOMPRESSED|SPARSE`. All profiles are lossless. DEFAULT preserves the existing ImageIO behavior. FAST preserves straight ARGB pixels, including transparent color values.
Large images can use an exact indexed palette. A sample of 32 scanlines
selects a specialized DEFLATE encoder for long color runs. Repeated spans
can refer back one scanline when it fits the 32 KiB history window.
The fallback streams filter-None data through zlib level 1. Compression
time and size depend on the document, and identical pixels can yield
different bytes. Other image types use ImageIO quality 0.9 for FAST. BALANCED uses 0.75, COMPACT 0.0, and UNCOMPRESSED 1.0. Compression quality controls encoding effort, not pixel fidelity. Java applications can use `PngOutput.write(image, path, profile)`. Faster profiles may produce larger files. See [benchmark guidance](../PERFORMANCE.md).

## Virtual files

Pass a `VirtualFileSystem` to the interpreter with an explicit input map,
a set of writable names and a byte limit. Names never resolve to host paths.
Inputs are copied. Any writing mode requires an allowed output name.
A committed output takes precedence over a same-named input. The special
channels `%stdin`, `%lineedit` and `%statementedit` accept only `r`.
`%stdout` and `%stderr` accept only `w` and require explicit authorization.

| Mode | Initial content | Position and operations |
| --- | --- | --- |
| `r` or `r+` | Existing file required | Start at zero, read only or read and overwrite |
| `w` or `w+` | Empty | Write only or read and overwrite |
| `a` or `a+` | Existing content or empty | Start at the end, always append writes, allow reads with `a+` |

Use `setfileposition` within the current extent. It flushes pending writes
before seeking. Call `flushfile` or `closefile` before collecting output
with `VirtualFileSystem.output`. On an output file `resetfile` discards
writes since the last flush. Copies of the file object share a position.
Restricting one reference with `readonly`, `executeonly` or `noaccess`
leaves the other references unchanged.

In explicit language profiles, reading past the end closes a named input.
Compatibility mode keeps its legacy rewind behavior for named inputs.
A Level 3 `ReusableStreamDecode` stream stays open at end of data and
rewinds on `resetfile`. Both values of `AsyncRead` use eager buffering.
`Intent` is a hint. Only the outer `CloseSource` controls whether closing
the reusable stream also closes its original file. No physical file,
printer or terminal is required.

## Bounded file input and image decoding

`EpsReader.readStreaming(Path)` inspects textual DSC in a first pass and interprets
raw bytes in a second pass without retaining the entire source. Keep the input
file unchanged during both passes. `Interpreter.executeStreaming(InputStream)`
and `renderStreaming(InputStream)` accept caller-owned byte streams. For multiple
pages use `renderPagesStreaming(InputStream, Consumer<Page>)` to receive each
completed page synchronously instead of retaining all pages. This preview
mode also emits an unfinished page if it contains marks, or a blank page
for an empty input.

Use `renderJobStreaming(InputStream, Consumer<Page>)` for a complete print
job. It sends only pages released by the device. At normal end of input,
the active page device calls EndPage with reason 2. The default procedure
discards an unfinished page. A custom procedure can release it, for example
to flush a partly filled sheet. If the job quits or raises an unhandled
error, the interpreter runs no final page callback. The caller retains
ownership of the input stream in either mode.

Read-only filters support `ASCIIHexDecode`, `ASCII85Decode`, `RunLengthDecode`,
`FlateDecode` and `LZWDecode` (including `EarlyChange` 0 or 1). Supported sources
include strings, procedures returning strings, `currentfile` and other decoding filters.
At Level 3, `LZWDecode` also accepts `UnitLength` from 3 to 8 and Boolean
`LowBitFirst`. Units smaller than a byte require prediction to be disabled.

Encoding filters accept writable strings, procedures and writable files.
Close the filter to finish its stream before reading the destination. For
example, the following Level 2 program leaves `true` after a round trip.

```postscript
/buffer 128 string def
buffer /LZWEncode filter dup (ink) writestring closefile
buffer /LZWDecode filter 4 string readstring pop (ink) eq
```

- `LZWEncode` and `FlateEncode` support 1, 2, 4 and 8 bits per component
  in predictor rows. At Level 3, predictor 15 selects a PNG function per row.
- `CCITTFaxEncode` supports Group 3, mixed coding and Group 4 using compressed
  modes. Supply a `FaxDecoder` provider such as `PortableJpegDecoder` for
  `CCITTFaxDecode`. Mixed streams without line tags use the K schedule.
  The existing host path for bounded Group 4 strips uses explicit Rows.
- `DCTEncode` writes 8-bit baseline sequential JPEG with one to four
  components. Supply Columns, Rows and Colors. Sampling factors, QFactor,
  quantization and Huffman tables can be supplied. The portable DCTDecode filter
  accepts one to four components for baseline images. Two-component scans
  yield raw interleaved pairs. A dictionary can supply missing quantization
  and Huffman tables. Embedded tables take precedence. See the
  [filter review](../conformance/filter-parameters.md) for limits.
  Lossy output can differ between encoders even at the same QFactor.

`image` and `imagemask`
accept ImageType 1 dictionaries; `colorimage` supports interleaved or per-channel
DeviceGray/RGB/CMYK data. In explicit language profiles, Level 1 requires
procedures, while Levels 2 and 3 can reuse direct string sources. A short
file or an empty callback leaves missing rows blank. The default
compatibility profile retains strict length checks and accepts
16-bit big-endian image components. For 12- and 16-bit input, profiled CMYK is converted before
rounding to the 8-bit display model. This does not provide 16-bit output.
Dictionary images also support Indexed, Separation, DeviceN and selected CIE color spaces.
CMYK uses an unprofiled subtractive fallback by default. Browser callers can
[supply a sampled display transform](../browser/README.md#supply-a-cmyk-display-table)
generated from local profiles. Interpolation between samples is approximate.
Flate and LZW support
TIFF horizontal differencing and PNG row predictors with bounded row buffers.
An optional DCT provider (Java ImageIO in the desktop CLI) decodes bounded
8-bit grayscale, three-component and four-component CMYK/YCCK JPEG streams,
including progressive JPEG. Adobe APP14 color transform is respected for four
components; decoded ink polarity is preserved for the image Decode array.
ImageType 3 accepts aligned Type 1 DataDict and MaskDict grids. For
InterleaveType 1, each pixel starts with a mask sample at the data bit
depth. For type 2, mask rows precede the corresponding data rows.
Either height must divide the other. With a coarser mask, each packed mask
row precedes a whole group of data rows.
Type 3 uses independent sources. Types 2 and 3 use a one-bit stencil.
Decode [0 1] paints zero samples and [1 0] reverses the polarity.
Types 2 and 3 can have different resolutions when both ImageMatrix
values describe the same footprint and axes. With both Interpolate flags false, the raster uses the least common
multiple of the two sample counts on each axis. Relatively prime dimensions
can exceed the pixel budget. ImageType 3 honors Interpolate separately
on DataDict and MaskDict. A selected plane uses bilinear sampling at pixel
centers. The other plane retains sharp edges. This grid accounts for the
page span in points and still counts against the image budget. Ghostscript
can use hard edges for the same mask at 72 dpi. Set
`maskSampling: "nearest"` in the browser or select
`Interpreter.MaskSampling.NEAREST` on the JVM for hard mask edges.
The browser requests pixelated sampling for images with
Interpolate false.

ImageType 4 uses a MaskColor array of one value or one inclusive range per
component. Matching takes place before Decode. The resulting alpha mask
is preserved in PNG, SVG and PDF. ImageTypes 1 and 4 accept Interpolate. The desktop rasterizer selects bilinear sampling when requested. PDF and SVG viewers control their own sampling. Other image types and arbitrary host filesystem access remain unsupported. See [conformance](CONFORMANCE.md).

## PDF output and color management

Use different input and output paths. The PDF adapter writes vector paths, clipping, strokes and raster images
(including image masks) to PDF 1.4, without an external PDF library. Text uses
glyph outlines rather than embedded PDF fonts. EPS bounds are taken from DSC;
multi-page PostScript uses the supplied viewport in points unless the page specifies its own size.

```sh
java -cp "$CP" io.github.carstenartur.postscript.render.EpsPdfCli input.eps output.pdf
java -cp "$CP" io.github.carstenartur.postscript.render.PsPdfCli input.ps output.pdf 595 842
```

Java callers can use `PdfRenderer.render(page, viewport)`, or open a streaming
`PdfRenderer.Document`, add pages and call `finish()`. The caller owns the
output stream. Output bytes and PDF object counts are limited. For color-managed
CMYK input, pass a host-selected profile using
`-Dpostscript.cmykProfile=/path/to/profile.icc` before the Java CLI class name.
DeviceCMYK path and image colors are converted to display RGB consistently;
the PostScript file cannot select a host path. This is input-profile conversion,
not PDF/X, output-intent or separation-preserving output.


## Extended language and portable builds

The interpreter supports
resource lookup/registration, stop/stopped, logical VM accounting, additional
read/write/token operators, page devices, clippath, tiling patterns and shfill.
See [the limitations and
verification inventory](CONFORMANCE.md).

- Composite Type 0 FMapType 2/4/5 (nested) and root 3/8 and host-decoded Type 42 TrueType outlines
  support show, stringwidth and filled charpath, including nested descendants
  in these mappings. A portable unhinted provider handles glyf, OpenType CFF1 and CFF2 outlines and
  explicit TTC face selection (/FontIndex extension).
- PageSize / NumCopies / Orientation, colored and uncolored tiling fills, and Type 1–7
  shadings are implemented, including 1/2-dimensional sampled and calculator
  functions, Type 4/5 Gouraud meshes and Type 6/7 Coons/tensor patches.
  Gray/RGB/CMYK use native PDF shading (explicit ICC profiles when available)
  and bounded analytic/tessellated raster output for SVG/Java2D.
  Pattern masks, pattern strokes and approximate strokepath are supported
  with desktop or bounded approximate portable geometry.
- The [browser/npm package](../browser/README.md) compiles the same portable
  interpreter to both JavaScript and WebAssembly GC using an optional Maven
  profile. Desktop-only services are not implicitly available in the browser.

## Archive output on the JVM

After `mvn compile`, set SRGB to an sRGB display profile you have permission to
embed. The CLI accepts ICC versions 2 and 4 up to 16 MiB. It samples a small
RGB grid to reject obviously incompatible profiles. This check cannot establish
the profile's provenance or guarantee color fidelity.

```sh
SRGB=/usr/share/color/icc/sRGB.icc
java -Dpostscript.pdf=2b -Dpostscript.srgbProfile="$SRGB" -cp "$CP" \
  io.github.carstenartur.postscript.render.EpsPdfCli corpus/raster-operators.eps target/example-2b.pdf
verapdf --format text --flavour 2b target/example-2b.pdf
```

For multiple pages use the same JVM options with `PsPdfCli input.ps output.pdf 595 842`.
The last two arguments specify fallback page dimensions in points. The Java API
is `PdfRenderer.pdfA2b(Files.readAllBytes(profile)).render(page, viewport)`.
The default constructor produces ordinary PDF 1.4. Unconverted CMYK images
retain all four channels and the overprint graphics state. For native CMYK,
Separation or DeviceN paint, imagemask writes a one-bit stencil in that
color space. The sRGB archive path uses a resolved appearance and rejects
unresolved spot colors and overprint. Supplying a host
color conversion or using the sRGB archive path produces RGB image data.
The archival renderer emits PDF 1.7 with XMP identification, a document ID
and an embedded RGB output intent. Glyphs become outlines. Do not expect
searchable text, tagging, a faithful substitute for missing fonts or PDF/A-2u.

The archive policy rejects unresolved ink and threshold descriptors, unprofiled
CMYK shadings and page extents over 14,400 points. Use a suitable source profile
for CMYK. The CLI stages archive output beside the destination and requires
atomic replacement support. Library users writing to streams should discard
incomplete output on failure. Validate every finished file before archival
ingestion and visually compare it with an approved rendering. A passing file
can still contain the wrong glyphs or colors. The browser
[EPS-to-PDF API](../browser/README.md#convert-eps-to-pdf) produces ordinary
PDF. It does not apply the JVM archive policy.

Run `python3 scripts/verify-pdfa.py --srgb "$SRGB" --verapdf verapdf` from the root.
The script checks thirty-eight positive files, a deliberately ordinary PDF and two
export errors. The validator and ICC profile are external inputs.

## Variable TrueType fonts

On the JVM and in the browser, add `/VariationAxes << /wght 650 >>` to an
embedded Type 42 or CIDFontType 2 dictionary containing a variable TrueType
sfnt. This project extension uses four-character axis tags and design units.
Omitted axes take their defaults. Unknown tags and values outside the axis
range fail with invalidfont. The portable decoder uses fvar, optional avar
version 1 and gvar, including sparse point interpolation and phantom-point
advance adjustments. The face cache distinguishes axis maps.

HVAR and VVAR advance deltas take precedence over their respective phantom
deltas. The decoder accepts implicit and explicit delta-set indices. It
limits each row to 4096 region contributions. This path is unhinted.
It does not apply side-bearing or vertical-origin maps, MVAR,
avar 2, shaping or composite USE_MY_METRICS overrides. Cross-check
production fonts against a trusted instance. The synthetic regression compares
default, intermediate and maximum weight, without claiming general font parity.

### CFF2 outlines

The portable provider reads CFF2 charstrings with vsindex and blend, local
and global subroutines, implicit returns and FDSelect formats 0, 3 and 4.
Use VariationAxes to select a design instance. Run
`python3 scripts/verify-cff2.py --browser` after building the JVM and
browser targets. The generated triangle exercises one weight axis at four
coordinates. Private dictionary variation of hints, arbitrary FontMatrix
values and shaping are outside this test.

### Preparing a static instance

For trusted fonts with suitable embedding and modification rights, use the
optional Python helper with FontTools (tested with 4.61.1). Pin coordinates
before interpretation. Omitted axes use their defaults. Unknown, repeated,
non-finite and out-of-range values are rejected.

```sh
python3 scripts/instance-font.py font.ttf wght=650 > target/instance.ps
```

Append PostScript such as `/F /Identity-H [/Instance] composefont 10 scalefont setfont`
and draw two-byte glyph IDs from that font. Identity-V uses vertical metrics when available. With a single set of metrics, both writing modes use that set.
The resource contains the entire static font. Check its size against the input
budget, including hex expansion. The helper accepts glyf outlines and an instance
up to 1,000,000 bytes. It does not interpret axes at runtime, perform shaping,
or implement CFF2. The helper has no access to the interpreter's virtual files.

Run `python3 scripts/verify-instance.py` after compilation. Add `--browser`
after preparing the [browser build](../browser/README.md) to check the synthetic
heavy triangle in Chromium using runtime coordinates. Add `--raster` with
Ghostscript and Pillow installed to compare 720 dpi output with a static
FontTools instance rendered via Java2D. No third-party font is needed for these tests.

## Duplex and vector plates

Set `<< /Duplex true /Tumble false >> setpagedevice` for long-edge printing
or use `/Tumble true` for short-edge printing. Explicit simplex and duplex
settings become PDF viewer preferences. The PDF catalog declares version 1.7
when required. The printer decides whether to honor them. Mixed preferences
within one PDF are rejected.

Use `<< /PageOffset [3 4] >> setpagedevice` to move the default origin
three points right and four points down in physical page coordinates.
The offset survives initmatrix and initgraphics. The physical clip stays fixed.

An explicit NumCopies from 1 to 100 overrides the legacy #copies value.
Use /NumCopies null to resume lookup on each showpage and copypage.
The default is one copy. Counts above 100 are rejected.

Use page procedures to decorate pages or combine logical pages. This example
adds two small marks to every emitted page. `Install` shifts the default
origin once when the device is configured.

```postscript
<< /Install { 2 0 translate }
   /BeginPage { pop gsave 0 1 0 setrgbcolor 0 1 5 5 rectfill grestore }
   /EndPage { 2 ne exch pop dup {
       gsave 1 0 0 setrgbcolor 10 11 5 5 rectfill grestore
   } if }
>> setpagedevice
showpage
```

`BeginPage` receives the number of completed pages in this activation.
`EndPage` receives that count and a reason. Return true to emit the
page or false to retain its marks for a later page. The example returns
false on device deactivation (reason 2). Use `showpage` explicitly to finish
a job. At Level 2, `copypage` uses reason 1 and retains the page and count.
At Level 3 it uses reason 0 like `showpage` and advances the count.

Use `currentpagedevice` to inspect the read-only configuration. On this
virtual device an unknown key normally causes `configurationerror`.
For example, `<< /Tray 2 /Policies << /Tray 1 >> >> setpagedevice`
allows an unsupported tray request to be ignored. A supplied
`PolicyReport` procedure receives the ignored keys and policy codes.
The device cannot select physical trays or prompt an operator.

For native inks, use one JVM renderer per
colorant. The following produces an opaque grayscale image at 300 dpi.

```java
var renderer = new InkPlateRenderer("Cyan", 300.0 / 72, 30_000_000);
var plate = renderer.render(page, viewport);
```

Choose Cyan, Magenta, Yellow, Black or an exact Separation or DeviceN name.
White means no ink. Overprint can leave an earlier mark intact. Consecutive
marks with the same Type 3 screen form one layer. Each screen starts
at the upper left of the raster. Layers composite in paint order, preserving
earlier marks outside the current geometry. The cumulative layer budget is
the larger of eight million pixels and the configured single-image limit.
Native CMYK images retain their individual samples, including zero process
components in overprint mode. A stencil uses the current native ink.
On continuous-tone native CMYK vector pages, the renderer also applies
enabled trapping zones. Define a zone before painting, for example:

```postscript
/Trapping /ProcSet findresource begin
<< /Enabled true /TrapWidth 0.25 >> settrapparams
0 0 moveto 100 0 lineto 100 50 lineto 0 50 lineto closepath settrapzone
end
1 0 0 0 setcmykcolor 0 0 50 50 rectfill
0 1 0 0 setcmykcolor 50 0 50 50 rectfill
```

Later zones take precedence, including disabled ones. A page with spot inks,
rasters or threshold screens uses the ordinary plate renderer without trap
spreading. See [coverage and device limits](../conformance/separations.md).
Profile-converted or RGB images, shadings and marks without native ink data are
rejected. The result is a plate preview. Verify actual print conditions on
the target device. PDF/A export still requires resolved RGB appearance.

## Local Maven installation

Download and extract the [alpha.6 release ZIP](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.6).
Use Maven 3.9+ with JDK 25. From the extracted directory, verify the files
and install the standalone artifact into your local Maven repository.

```sh
sha256sum -c SHA256SUMS
mvn org.apache.maven.plugins:maven-install-plugin:3.1.2:install-file \
  -Dfile=java-postscript-0.1.0-alpha.6.jar \
  -DpomFile=java-postscript-0.1.0-alpha.6.pom
```

Add this entry inside the consuming project's `dependencies` element.

```xml
<dependency>
  <groupId>io.github.carstenartur</groupId>
  <artifactId>java-postscript</artifactId>
  <version>0.1.0-alpha.6</version>
</dependency>
```

The released alpha.6 artifact embeds its own core. When using AFP in the
same application, use the [current Maven build](../DEVELOPMENT.md) and
its matching Document Core modules instead.
