# Portable SVG at 600 dpi

This experiment uses the shared SvgTarget. The older direct SVG API and
the direct raster path are separate. BrowserApi.selectedSvg() serializes
the selected prepared page. Call clearRasterPage() in a finally block.

The fixed list contains the original 1,000 plus 250 additional PostScript
and EPS inputs. The test addresses page 1 at the existing DSC offset and
device size. It does not test all pages of multi-page jobs or AFP input.
The same interpreter entry point runs on the JVM and in TeaVM JavaScript
and WebAssembly GC. Each engine produces a standalone SVG string.
Chromium decodes SVG on white at 600 dpi. Identical strings within one
case share a rasterization after exact equality comparison. Different
strings are rasterized separately. Thus this checks serialization and one
SVG consumer, without claiming agreement across different SVG consumers.

Ghostscript renders the source directly to RGB with 4-bit text and graphics
antialiasing. Each channel contributes its absolute difference to the
error sum. Divide by 765 times the pixel count for mean absolute error
and by the reference ink sum for relative error. A pass requires both
images to have positive ink, MAE at most 0.02 and relative error at most
0.20. No alignment correction, tolerance change or native raster fallback
is allowed. Export failures count against the denominator.

## Reproduction

Build with JDK 25 and Maven using `mvn -Pbrowser -DskipTests package`.
Use the frozen manifest, restoration scripts and checksums from the
measurement bundle. Set P to the absolute JavaPostScript checkout and
CHROME_BIN to a Chromium executable. Install Python Playwright, Ghostscript,
URW Base35, curl, dpkg and prlimit. Run from the bundle's corpus directory.

```sh
python restore.py
python fonts.py /usr/share/fonts/opentype/urw-base35
python "$P/scripts/sample-cmyk.py" /usr/share/color/icc/ghostscript/default_cmyk.icc /usr/share/color/icc/ghostscript/default_rgb.icc cmyk21.bin --grid 21
export P CHROME_BIN
bash svgjava.sh >java-final.log
python "$P/scripts/check-svg-corpus.py" "$P/target/browser" >run.jsonl
python "$P/scripts/verify-svg-results.py" run.jsonl
```

The check accepts zero-based indices for sharded runs. The verifier takes
one or more disjoint JSONL shards, checks the input digests and dimensions,
recomputes the decisions from channel sums, writes svg-results.csv and
exits with status 1 when any case fails. Keep browser crashes in the raw
log. Only rerun missing measurements or infrastructure failures. Report
these separately from reproducible export and quality failures.

## Local result on 27 December 2026

Ghostscript 10.05.1, Chromium 138.0.7204.0, Java 25 and TeaVM 0.17.1.
Each engine passed 976/1,000 plus 250/250, or 1,226/1,250 (98.08%).
The first batch pass recorded 1,210 successes, 14 threshold failures,
10 export failures and 16 browser crashes. All 16 completed and passed
in fresh processes using the same settings. The unmodified first run
and the isolated reruns are both included in the bundle.

1,135 of the 1,240 successful exports produced exactly the same SVG text
on all three engines. Two inputs (910 and 1155) had different absolute
error sums between the JVM and the two browser engines. Both passed.
Equal error sums alone cannot establish equal pixels.

All engines failed the same 24 cases. Zero-based indices below refer to
the pinned manifest. Compare the direct raster benchmark separately.

| Failure | Indices |
| --- | --- |
| Visual thresholds | 131, 169, 219, 317, 371, 407, 507, 532, 748, 751, 766, 812, 893, 926 |
| Memory budget | 139, 640 |
| Shading | 235, 562, 755, 930 |
| Gradient geometry or extension | 594 |
| Stencil clip | 293 |
| Duplex | 793 |
| Mesh | 799 |

The 88 MiB browser worker budget covers host font bytes,
Unicode maps, estimated glyph cache payloads and shared portable decoder
scratch. Replacing fonts prepares a new map before closing the old one.
This temporarily overlaps two budgets. SVG strings, browser layout, VM
overhead and external consumers require additional memory.
