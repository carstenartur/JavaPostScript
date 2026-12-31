# JavaPostScript Importer for Fiji

Use **Fiji with Java 21 or later**. Remove the standalone Java 25 ImageIO
plugin and any earlier manual copies first. In **Help › Update… › Manage
update sites** enable **JavaPostScript Importer**, or add the following
unlisted site. Apply changes and restart Fiji.

```text
https://carstenartur.github.io/JavaPostScript/fiji/postscript/
```

## Choosing a File › Import command

PostScript is executable. **Only open trusted programs in the two Trusted
commands**, including when extracting images. Both run in Fiji.

* **Trusted PostScript or EPS...** renders calibrated RGB. Set 1–1200 dpi,
  a background (six hex digits, white by default) and a one-based page.
  Page 0 opens the complete stack. Use Virtual to replay pages on demand.
  Duplicate before editing. The cache holds up to three pages within 64 MiB.
  A cache miss can execute earlier pages again to recover definitions.
  Inspect Image › Show Info for bounds, resolution and page details.
* **Trusted PS channels...** with image 0 returns red, green, blue and
  alpha as four 8-bit slices. Alpha 0 means transparent. Positive image
  numbers select decoded raster placements on the selected page in drawing
  order. Inspect gray, mask, RGB, RGBA or CMYK samples at native dimensions,
  before page transforms. The placement matrix is in Info. These are decoded
  samples, not the original compressed stream or calibrated page distances.
* **Isolated PostScript or EPS...** returns one calibrated RGB page on
  white. Only this command uses the Linux container described below.

Limits include 8,000,000 input bytes, 256 pages and 40 million pixels per
eager stack or virtual page. Estimates cover retained pixels only. Fonts,
unsupported operators and bounding boxes can change measurements. Verify
a known distance and inspect the output before using quantitative results.

## Try a measurement

Download [ruler.eps](https://carstenartur.github.io/JavaPostScript/fiji/postscript/ruler.eps)
and [measure.ijm](https://carstenartur.github.io/JavaPostScript/fiji/postscript/measure.ijm).
Inspect both files, run the macro via Plugins › Macros › Run and select the
EPS. Its 36-point black square spans 72 pixels at 144 dpi (12.70 mm).
Try page 1, image 1 in the channels command for the adjacent 2 × 1 raster.
With [pages.ps](https://carstenartur.github.io/JavaPostScript/fiji/postscript/pages.ps)
the following macro opens a red page followed by a blue one.

```javascript
path = File.openDialog("Select pages.ps");
run("Trusted PostScript or EPS...", "open=["+path+"] resolution=144 page=0 virtual background=FFFFFF");
```

## Isolated import on Linux

Requires a trusted local Docker Engine, /usr/bin/docker, access to
/var/run/docker.sock and an installed plugin JAR readable by UID 65534.
On that host, provision the pinned runtime once with

```sh
docker pull eclipse-temurin:21-jre-jammy@sha256:c49679030e6d840bd2ec87f6f0fe4bef44f788db4b80128c2b09f71563aa1a7f
```

The container reads stdin, runs without networking or capabilities, with
a read-only root and plugin mount, 32 MiB temporary space, one CPU, 64
tasks, 768 MiB memory and a 35-second timeout. The host checks a bounded
raw pixel response and waits up to 50 seconds. Failure stops the import.
There is no automatic pull or in-process fallback. See [security](../SECURITY.md)
for residual risks and host requirements.

## Build and verification

From the repository root with JDK 21, Maven and a disposable Fiji installation

```sh
python3 fiji/build.py
xvfb-run -a bash fiji/check.sh /path/to/Fiji target/fiji --docker
```

Omit --docker to run the packet, updater, measurement and UI checks without
the container. The Pages workflow also retains the prior updater record.
The MIT bundle builds the existing interpreter and ImageIO adapter with
the same document-core version as the root POM. It selects scalar RGB on
Java 21, relocates project classes under jpsfiji, uses the host ImageJ
API and omits global ImageIO service registration. No Ghostscript,
Bio-Formats, JRE, Docker or third-party fonts are distributed in this JAR.

## Reference comparison

For 1,250 PS/EPS inputs the Java 21 adapter rendered **898** first pages at
600 dpi on white. **352** raised IIOException. Of those rendered, **323**
differed in dimensions from the integer Ghostscript viewport. We did not
resize or score them. Of **575** equal-sized pairs, **24** matched exactly
and **501** met both tolerances below. This is a first-page import test,
not a whole-document fidelity rate.

The independent Bio-Formats 8.5.0 EPSReader probe returned no complete
first planes for this corpus (905 FormatException, 199 NullPointerException,
121 NumberFormatException, 13 worker exits and 12 timeouts). A 16 × 16
grayscale EPS created with EPSWriter returned 256 bytes. This tests that
specific raster reader, not all Fiji openers or general EPS support.

To reproduce with your own trusted fixtures, compile Compare.java and
BioProbe.java separately with -proc:none, target/classes from the Fiji
build, document-core dependencies, Fiji jars and zstd-jni on the class
path. Run Compare BASE 0 1 with the same class path, -Xmx580m and
-XX:ActiveProcessorCount=1. The recorded run used three shards (0, 1, 2
with divisor 3). The Bio-Formats child has 8 seconds per response.
BASE/cases72.tsv has index, SHA-256, x, y, width and height in points,
tab-separated. Supply ps/HASH.ps and gs/600-HASH.zst with row-major RGB8
bytes under BASE. We used 914 existing references and regenerated 336
from verified inputs with the reference script's Ghostscript ppmraw
settings (4-bit text and graphics antialiasing).

[Results](results.tsv) list index, Bio-Formats result, reference dimensions,
adapter result and, for equal sizes, absolute channel error E and reference
ink I (sum of 255 minus each channel). Require E/(765 × width × height)
≤ 0.02 and E ≤ 0.20 × I with I positive. The external tools and corpus are
not part of the plugin.
