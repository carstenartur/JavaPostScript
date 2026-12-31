# JavaPostScript Importer for Fiji

Use **Fiji with Java 21 or later**. Remove the standalone Java 25 ImageIO
plugin and any earlier manual copies first. In **Help › Update… › Manage
update sites** enable **JavaPostScript Importer**, or add the following
unlisted site. Apply changes and restart Fiji.

```text
https://carstenartur.github.io/JavaPostScript/fiji/postscript/
```

## Choosing a File › Import command

PostScript is executable. **Only open trusted programs in the three trusted
commands**, including when extracting images. All three run in Fiji.

* **Trusted PostScript or EPS...** renders calibrated RGB. Set 1–1200 dpi,
  a background (six hex digits, white by default) and a one-based page.
  Page 0 opens the complete stack. Use Virtual to replay pages on demand.
  Duplicate before editing. The cache holds up to three pages within 64 MiB.
  A cache miss can execute earlier pages again to recover definitions.
  Inspect Image › Show Info for bounds, resolution and page details.
* **Large trusted PostScript or EPS...** explicitly allows larger files,
  pages and more interpreter work. Start with one page. A 100 million
  pixel RGB page needs about 381 MiB just for the pixel array. Allow
  additional heap for the source, interpreter, shading, images and Fiji.
  In a macro use `run("Large trusted PostScript or EPS...", "open=["+path+"] resolution=600 page=1");`.
* **Trusted PS channels...** with image 0 returns red, green, blue and
  alpha as four 8-bit slices. Alpha 0 means transparent. Positive image
  numbers select decoded raster placements on the selected page in drawing
  order. Inspect gray, mask, RGB, RGBA or CMYK samples at native dimensions,
  before page transforms. The placement matrix is in Info. These are decoded
  samples, not the original compressed stream or calibrated page distances.
* **Isolated PostScript or EPS...** returns one calibrated RGB page on
  white. Only this command uses the Linux container described below.

| Command | Input bytes | Pages | Pixels per stack or virtual page | Steps per execution |
|---|---:|---:|---:|---:|
| Trusted RGB or channels | 8,000,000 | 256 | 40 million | 20 million |
| Large trusted RGB | 16,000,000 | 2,048 | 100 million | 120 million |
| Isolated single page | 8,000,000 | 256 | 40 million | 2 million |

The large command allows 600 million cumulative shading grid pixels per
render. There is no automatic escalation. If the standard command reaches
a limit, lower the resolution or select the large command for trusted files.

Fiji uses the outer DSC BoundingBox, rounds fractional edges outward to
whole points and anchors the raster at the lower left. The print rendering
profile uses device-positioned glyphs and preview stroke coverage. To use
the previous tighter HiResBoundingBox and geometric rendering for trusted
imports, start Fiji with `-Dpostscript.fiji.hires=true`. The standalone
ImageIO reader still prefers HiResBoundingBox. Check a known distance
before using measurements, especially if fonts have been substituted.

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

## Print proof at 600 dpi

The Fiji importer now passes the actual device origin, resolution and pixel
dimensions to the interpreter. It uses document-core's polygon rasterizer
with Java2D fallback. No reference images are needed at import time.

For a **trusted** file choose **File › Import › Large trusted PostScript
or EPS...**, page 1, resolution 600, white background. Use the same fonts
and CMYK conversion as the printing environment.

* Leave **Viewport** empty for the document bounds. To reproduce a known
  print area, enter four numbers in points, separated by spaces. The order
  is lower-left x, lower-left y, width, height. These are dimensions,
  not the upper-right coordinates. The area controls the device before
  execution. Image › Show Info records both the source and selected area.
* Leave **CMYK** empty for the default conversion or select a local
  21-point CMYK-to-sRGB table. The JVM property `postscript.previewTable`
  supplies its default path. The file is read once per import. A virtual
  stack retains the same conversion when a page is replayed.

For the comparison we used installed URW Base 35 fonts and the local
table from the earlier browser run. With Pillow installed, the following
command recreated that table from the local test profiles. Substitute
your own profile directory. Neither the profiles nor the table or fonts
are bundled with the MIT plugin.

```sh
python3 scripts/sample-cmyk.py "$ICC/default_cmyk.icc" "$ICC/srgb.icc" grid.bin --grid 21
sha256sum grid.bin
```

The test table had SHA-256
`9ca11fd57dde77add8c0b4f9033c6f6206a1f26df4f6951596f03295b0bdced7`.
Other fonts and profiles can change the result.

```javascript
run("Large trusted PostScript or EPS...", "open=[/data/job.ps] resolution=600 page=1 viewport=[203 311 205 170] cmyk=[/data/grid.bin]");
```

## Current reference comparison

We tested the same 1,250 SHA-256 verified files, first page only, on white.
A pass requires nonblank output, mean absolute RGB error at most 2% of full
scale and summed absolute error at most 20% of reference ink. The original
Ghostscript RGB references were used at their original sizes.

| 600 dpi run | Opened | Same dimensions | Both thresholds | Exact |
|---|---:|---:|---:|---:|
| Published #289 including #290 | 1,250 | 1,249 | 1,160 | 332 |
| Print device, manifest areas, default CMYK | 1,250 | 1,250 | 1,196 | 316 |
| Print device, automatic bounds, sampled CMYK | 1,250 | 1,249 | 1,249 | 316 |
| Print device, manifest areas, sampled CMYK | 1,250 | 1,250 | 1,250 | 316 |

All 89 formerly out-of-tolerance pairs now pass. Device and rendering
changes including the #291 color fix recovered 35 of those cases. The
matched color conversion recovered the remaining 54. All previous passes
still pass, although fewer images match byte for byte. The largest errors
in the last row were 1.24% of full scale and 12.40% of reference ink.

Only case 222 has different automatic bounds. The original manifest uses
the box of an embedded EPS in a 21-page document. The explicit viewport
in the macro above reproduces this crop. Automatic mode keeps the full
Letter page. Case 821 exercises a copied default color rendering dictionary
and a CIEBasedABC image. The test in PrintDeviceTest reproduces the #290
regression with synthetic artwork.

[Per-file measurements](proof.tsv) record point coordinates, output size,
absolute RGB error before the change, error with default and sampled CMYK,
and reference ink. A dash denotes incompatible dimensions. No image
alignment, scaling or fixture-specific rendering rules are used.

To reproduce, use the Compare.java instructions below with `-Xmx610m`,
`-DskipBio=true -Dlarge=true -DmanifestViewport=true` and
`-Dpostscript.previewTable=/absolute/path/grid.bin`. Omit the viewport
flag to use automatic bounds. Omit the table property for the default
conversion. The three workers used one active CPU each. Check the
result rows with `python3 fiji/score.py part0.tsv part1.tsv part2.tsv`.

## Historical comparison before print device integration


We checked the same 1,250 SHA-256 verified inputs at 600 dpi on white,
first page only. All counts below use the original Ghostscript reference
dimensions. No resizing or post-render alignment was performed.

| Java 21 adapter | Opened | Same dimensions | Both tolerances | Pixel identical |
|---|---:|---:|---:|---:|
| Initial Fiji run | 898 | 575 | 501 | 24 |
| Trusted | 1,232 | 1,231 | 1,150 | 328 |
| Large trusted | 1,250 | 1,249 | 1,161 | 332 |

The initial 352 errors comprised 287 rejected DSC data sections, 31 step
limits, 16 missing JPEG providers, 10 raster limits, 3 missing fax decoders,
2 input limits, 2 zero page counts and 1 missing clip resolver. Of the 323
dimension mismatches, 158 had the same point bounds but rounded one pixel
too far, 140 used a different HiRes box, 22 used fractional bounds and
3 fell back to Letter (a deferred box, a blank header line and the nested
logo described below).

In the earlier run, standard import stopped at 12 raster, 3 step, 2 input and 1 shading
limits. The large command recovers those 18 cases. The only remaining
geometry difference is case 222. The reference takes a 205 × 170 point
box from a nested EPS logo in a 21-page document. Fiji keeps the outer
Letter page. That pair is excluded from pixel scoring. Of the other pairs,
88 exceed at least one error threshold. All 501 previous passes still pass.
The earlier WebAssembly test supplied explicit viewports and used another
raster path. Its results cannot be substituted for an ImageJ import test.

[Print results](print-results.tsv) give both modes and the large-mode
error and ink totals. For every successful standard import these totals
also agree with the large import.

The independent Bio-Formats 8.5.0 EPSReader probe returned no complete
first planes for this corpus (905 FormatException, 199 NullPointerException,
121 NumberFormatException, 13 worker exits and 12 timeouts). A 16 × 16
grayscale EPS created with EPSWriter returned 256 bytes. This tests that
specific raster reader, not all Fiji openers or general EPS support.

To reproduce with your own trusted fixtures, compile Compare.java and
BioProbe.java separately with -proc:none, target/classes from the Fiji
build, document-core dependencies, Fiji jars and zstd-jni on the class
path. Run Compare BASE 0 1 with the same class path, -Xmx620m and
-XX:ActiveProcessorCount=1. The recorded run used three shards (0, 1, 2
with divisor 3). Set -DskipBio=true for the two print runs and add
-Dlarge=true for the large command. The initial comparison used -Xmx580m.
The Bio-Formats child has 8 seconds per response.
BASE/cases72.tsv has index, SHA-256, x, y, width and height in points,
tab-separated. Supply ps/HASH.ps and gs/600-HASH.zst with row-major RGB8
bytes under BASE. We used 914 existing references and regenerated 336
from verified inputs with the reference script's Ghostscript ppmraw
settings (4-bit text and graphics antialiasing).

[Initial results](results.tsv) list index, Bio-Formats result, reference dimensions,
adapter result and, for equal sizes, absolute channel error E and reference
ink I (sum of 255 minus each channel). Require E/(765 × width × height)
≤ 0.02 and E ≤ 0.20 × I with I positive. The external tools and corpus are
not part of the plugin.
