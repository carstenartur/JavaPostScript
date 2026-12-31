# Inspect and compare print jobs

## Start with one job

Open [Print jobs](https://carstenartur.github.io/JavaPostScript/jobs.html)
and select **Scan job** on the built-in example. The three output sides
should give one color, one gray and one blank. Filter on blank, open page 3
and check whether it is an intentional back side. With two sets and rates
of 0.01 for gray and 0.07 for color, the estimate is 0.16. Printing all
marked sides as gray would cost 0.04 under that tariff.

For a trusted local PS file, check **Paper, fonts & limits** first. The
[viewer guide](../demo/README.md#print-jobs) describes the 10 MB limit,
the fixed 72 dpi viewport and the worker budget. Contents uses DSC labels
and media when available. It keeps embedded EPS documents out of the
page count. The technical tree takes you to the source of a resource or
an embedded document. Actual output determines the order. Reaching a late
page can require executing the preceding code.

Scan results include operation counts, fonts, source image pixels and
timings per side. Inspect a numbered preflight finding to see the isolated
paint. A substitution or media change can apply to the entire side.
Examples of warnings include a stroke below 0.25 pt, an image below 150 ppi
on an axis and visible color covering less than 0.5% of the page. A paint
may be clipped or covered. Its presence alone does not classify the page.
Paths with no text mapping cannot be used to recover the original font.
Preflight is a set of heuristics and does not certify press readiness.

To investigate expensive code, use the [debugger guide](../demo/PROFILING.md).
It covers page, line and procedure timings, direct and inclusive costs,
and stops on an output page, a point or a sampled area. An area test
can miss a thin stroke between sample points. Use a point on the stroke
for a targeted check. Timings depend on the host and include instrumentation.

## Run on the JVM

Use JDK 25 and the source build from the repository root.
Run only [trusted or isolated input](../SECURITY.md). The commands write
UTF-8 reports to standard output. The default report is JSON.

```sh
mvn verify
tool=io.github.carstenartur.document.analysis.PrintTool
sample=benchmarks/plate-overprint.ps
java -cp "target/classes:$(cat target/core.cp)" "$tool" analyze ps "$sample" --width 100 --height 20 --plates > plates.json
java -cp "target/classes:$(cat target/core.cp)" "$tool" analyze ps "$sample" --width 100 --height 20 --sets 2 --mono 0.01 --color 0.07 --format html > proof.html
java -cp "target/classes:$(cat target/core.cp)" "$tool" compare ps "$sample" ps "$sample" --width 100 --height 20 --format csv > match.csv
```

- The default media is 612 × 792 points for PS. Explicit page devices can
  change it. Resolution defaults to 72 dpi. Use `--dpi` from 1 to 1200
  within the raster and job budgets. A scan allows up to 100 million
  pixels per side and two billion overall. Resolution affects small marks.
  Use `-Dpostscript.maxSteps=600000000` before the class name for a trusted
  large job that exceeds 120 million interpreter steps.
- An all-white composite is blank. Any unequal RGB components make a
  side color. Remaining marked sides are gray. Rates default to zero and
  apply to marked sides, with blanks free. Source copies already emitted
  by the interpreter are counted. `--sets` multiplies these counts and
  areas. The estimate assumes a per-side tariff regardless of duplex.
- `RGB_ESTIMATE` assigns the common part of the three subtractive channels
  to black. For example, half a page of solid black gives 0.5 for K.
  JSON uses fractions, CSV and HTML use percentages. Equivalent cm² is
  the fraction times physical page area summed per colorant and set.
  These figures cannot predict physical toner mass or the device's click
  classification without printer-specific measurements.
- `--plates` requests native PostScript process and named plates. The
  example yields 60% cyan, 40% magenta and 50% Varnish at 72 dpi.
  Explicit CMYK, Separation or DeviceN marks are required. Unsupported
  paints or excessive plate budgets (including 16 million output pixels
  and 32 total channels) give a per-page `NO_SEPARATION` warning and
  RGB estimates. Check `coverageBasis` for mixed totals. Visible appearance
  still controls the tariff, even for transparent varnish. AFP analysis
  supports display estimates only.
- Success exits with 0. Differences, or non-informational findings under
  `--fail-on-warning`, return 1 with a report. A failure exits with 2.
  Treat file names, font names and colorant labels as potentially private.

## Compare all pages

In the browser **Compare this page** highlights individual changed pixels
on the selected PS side. For an entire job, run `compare` with two input
formats and paths. Both inputs are read once. The shared core compares
page dimensions and fingerprints of rendered pixels, then aligns matching
pages so insertions do not shift every later result. Results distinguish
same, changed, moved, inserted and removed pages. Page 0 means missing.
Repeated pages can make pairings ambiguous. A pixel match at one resolution
cannot establish equality of source code, separations or recipients.

Use `--ignore 10,20,80,40` for an 80 × 40 pixel rectangle starting at
(10,20) from the top left. Up to 32 rectangles may be excluded. These
masks leave `--text` (mapped text and structure) and `--resources`
(reported fonts, image counts and pixels, and producer hints) in force.
Resource inventories are bounded and do not compare binary font files.

For AFP versus PS, use the [shared Maven build](../DEVELOPMENT.md)
and include both thin JARs and all runtime dependencies once on the
class path. The
[AFP guide](https://github.com/carstenartur/afp/blob/main/docs/document-jobs.md)
includes a working build and integration check. Use matching media,
fonts and resource mappings before interpreting differences.

```sh
java -cp "$CP" "$tool" compare afp before.afp ps after.ps --dpi 144 --format html > comparison.html
```

## Embed the analysis

```java
import io.github.carstenartur.document.analysis.Estimate;
import io.github.carstenartur.document.analysis.PrintInput;
import io.github.carstenartur.document.analysis.PrintReports;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

try (var in = Files.newInputStream(Path.of("benchmarks/plate-overprint.ps"))) {
    var job = PrintInput.require("ps").analyze(in, 100, 20, 72, true);
    var cost = Estimate.price(job, 2, new BigDecimal("0.01"), new BigDecimal("0.07"));
    System.out.print(PrintReports.analysis(job, 72, cost, PrintReports.Format.JSON));
}
```

The service providers are discovered with Java ServiceLoader. Preserve
their service entries when packaging. Use `PostScriptAnalysis.analyze`
with a configured interpreter for custom fonts and limits. For incremental
display analysis, pass a source to `JobAnalyzer.scan` and consume each
immutable side. Discard partial results on failure. `JobComparison.compare`
accepts two sources for the full comparison.

## Reproduce the performance checks

For interactive latency, serve a built demo locally with the script below.
It needs Python Playwright, Chromium and a trusted document with at least
three output pages. Use the same input, paper, browser and interpreter
budget for both builds. Set `CHROME_BIN` to select an installed Chromium.

```sh
python3 scripts/check-job-navigation.py demo/site book.ps --paper Letter \
  --pages 1 2 3 2 1 --max-revisit-ms 200
python3 scripts/check-job-navigation.py demo/site book.ps --paper Letter \
  --pages 1 --scan
```

The first command measures the click through to the completed page status
and checks that returning to a page reproduces the same canvas pixels.
The example limit applies to every revisit. Choose pages that fit the
cache when testing hit latency. A first visit far into a sequential job can
still take time. The second command measures a complete scan separately.
For a long trusted job add `--extended` to both commands on both builds.
For example, this sequence includes two long forward jumps, two cache hits
and a step back to a page that the viewer can prefetch.

```sh
python3 scripts/check-job-navigation.py demo/site book-1089.ps --paper Letter \
  --extended --pages 1 2 33 545 546 545 546 1089 1088
```

Compare the `page` and `sha` fields of every row between builds. Time the
first visit separately from revisits. A jump still runs the intervening
PostScript, including definitions and changes to the graphics state.
The demo tests also check navigation decisions, byte-based eviction,
invalidation and scan cancellation without relying on wall-clock limits.

To test a renderer change against the private 600 dpi reference set, run
the **same** scripts on both builds from the corpus directory. It must
contain `72.tsv`, the source files and the compressed Ghostscript raster
references described in [the runner](../scripts/check-raster-corpus.py).
Set `SCRIPTS` to this checkout's absolute scripts directory and `OLD` and
`NEW` to the respective built browser engine directories.

```sh
render() {
  python3 "$SCRIPTS/check-raster-corpus.py" "$1" --runtime wasm \
    --fonts faces.bin --cmyk cmyk21.bin --rows 192 --pixel-hashes
}
render "$OLD" > before.jsonl
render "$NEW" > after.jsonl
python3 "$SCRIPTS/compare-raster-runs.py" before.jsonl after.jsonl \
  --expected-count 1250 --max-slowdown 10
python3 "$SCRIPTS/test_compare_raster_runs.py"
```

Each page fingerprint covers every valid RGBA byte, including the final
partial strip. It is the SHA-256 of the concatenated binary SHA-256 strip
digests. Keep the strip height and reference settings identical. The
comparator rejects incomplete pairs, failed Ghostscript checks, altered
pixels and invalid timings. Hashing and reference I/O are excluded from
the measured render time. The optional slowdown threshold applies to
total render time. Only set it on a stable host with a fixed CPU and
memory budget. Use repeated, alternating runs for performance claims.

In the JVM CLI, `compare` can process the two independent inputs in parallel.
Use `--serial` for one reader at a time. Both modes retain page order.

## Review a batch in the viewer

After **Scan job**, open **Color review & ink**. Enter the rates under
**Estimate cost**. Use the candidate list to visit pages with a small
colored fraction. Highlight visible marks or preview grayscale. Inspect
a potential source paint and its byte offset in the outer program.
A procedure call can generate several marks. The first 16 possible
sources include rasters, gradients and covered paints. Changing views
leaves the input and the original preview unchanged.

Select a plate or the heatmap for a local estimate. The chart below it
shows average estimated ink in output order. Select a bar to jump to
that page. The current page appears in pink.

- [Search mapped text and group recurring headings](text-search.md)
- [Review physical sheets and recipient starts](sheet-view.md)
- [Compare jobs, mask areas and exchange manifests](../demo/COMPARE-JOBS.md)
- [Inspect repeated forms and variable regions](../demo/RECURRING-FORMS.md)
- [Inspect resources](resource-audit.md)
- [Reduce a reproducible interpreter failure](failure-reducer.md)

Edit **Preflight profile** and choose **Save .properties** to reuse the
rules on the JVM. The browser checks the fixed paper preview. In JVM
reports the source can request a different paper size. The trace color
threshold is an advisory rule in both places.

For a source build use `CP="target/classes:$(cat target/core.cp)"` in the examples below.
## Production review and CI

Use the same UTF-8 properties file for the AFP and PS providers. The values
below are examples for A4 at 72 dpi. Omit a rule to disable it. The check
counts the output sides already present in the input.

```properties
widthPt=595
heightPt=842
minFontPt=6
minImagePpi=150
minStrokePt=0.25
maxInkPercent=175
maxMarkedPercent=75
traceColorPercent=0.5
blank=even-only
rejectSubstitution=true
allowedSpots=Varnish,Blue
addressPixels=58,125,235,82
gramsPerSquareMetre=4
```

Save this as `press.properties`. With the providers on the classpath, the
following commands produce machine-readable JSON.

```sh
tool=io.github.carstenartur.document.analysis.PrintTool
java -cp "$CP" "$tool" review afp job.afp --profile press.properties --dpi 72 > review.json
java -cp "$CP" "$tool" review ps job.ps --profile press.properties --width 595 --height 842 > ps.json
java -cp "$CP" "$tool" inspect afp job.afp > resources.json
java -cp "$CP" "$tool" manifest afp job.afp --width 595 --height 842 > comparison.afp.json
```

In a source build, run just the commands for the installed provider.
Use `review` in a CI shell step after Maven verification or invoke it with
the Maven Exec plugin's `exec` goal. Exit code 1 means the profile failed.
Invalid options, input or incomplete execution give a nonzero error code
and no completed report. Misspelled profile keys are rejected.

- Paper tolerances are half a point on each axis. The blank rule accepts
  `allow`, `reject` or `even-only`. Even page numbers assume a job that
  starts on a front and runs duplex without sheet breaks.
- The minimum measurements apply to reported text sizes, transformed
  strokes and image placement. A null value means no measurement.
  Outlines can lose the original font and point size. Type 1 text uses
  the transformed vertical extent of 1,000 font units.
- An empty `allowedSpots` value rejects named inks. Omitting the key permits
  them. Use exact names separated by commas. Truncated spot inventories
  fail an active palette rule.
- The address rectangle is x, y, width, height in pixels measured from
  the top left. It must fit the page and contain a visible mark. Change
  it with the resolution. A printed border can satisfy this check.
  Verify recipient values separately with barcode readback.
- `review` uses the RGB preview. It measures the largest combined ink
  estimate at a single pixel after assigning the neutral component to
  black. The maximum possible estimate is 200%. For a mass estimate enter
  the measured grams for one square metre of a solid plate on the target
  device. All four estimated plates share that factor. Uncalibrated mass
  stays null. Actual separations, overprint, device screening and cleaning
  losses can change consumption. Use native separations where available.
- Visible color candidates have a positive colored fraction up to the
  configured percentage. Bounds and masks use top-left pixels. Manifests
  contain ordered SHA-256 fingerprints of opaque RGBA pages in a fixed
  72 dpi viewport. Add `--ignore 10,20,80,40` for a white exclusion box.
  Use the same dimensions and ordered exclusions in the browser. Different
  rendering engines may produce different pixels.

## Proof process and named plates on the JVM

For explicit ink jobs such as `benchmarks/plate-overprint.ps`, use
`PlateProof.render` from the render package with the current
`PostScriptPage`. The output callback receives one grayscale image for
each ink. Keep generated filenames independent of untrusted ink names.
Here the caller supplies `directory`, a new, empty output directory.

```java
var sequence = new java.util.concurrent.atomic.AtomicInteger();
var heat = new java.util.concurrent.atomic.AtomicReference<java.awt.image.BufferedImage>();
var proof = PlateProof.render(page, 144, 280, Map.of("Cyan", 4.5, "Varnish", 3.2),
    (name, image) -> javax.imageio.ImageIO.write(image, "PNG",
        directory.resolve("plate-" + sequence.incrementAndGet() + ".png").toFile()), heat::set);
javax.imageio.ImageIO.write(heat.get(), "PNG", directory.resolve("total.png").toFile());
System.out.println(proof.peakPercent());
System.out.println(proof.grams());
```

The gray map represents combined coverage from white at zero to black at
400%. Pink marks pixels above the selected limit including spot inks.
The summary reports the unclamped peak and number of excess pixels.
Only colorants with a supplied rate in grams per square metre receive
a mass estimate. Use device measurements for production. The same
native restrictions as `--plates` apply. If the method fails, discard
partial outputs. It never substitutes a screen estimate.
