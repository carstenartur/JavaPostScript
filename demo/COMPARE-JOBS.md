# Compare entire print jobs

In Print jobs, open and preview a trusted PostScript file. Expand **Compare this page or entire jobs**, choose a second PS file and press **Compare all pages**. The first job's engine, paper, fonts and execution budget apply to both jobs. **Compare** still highlights just the current page against the same page number.

To exclude changing text such as a date, enter up to 32 rectangles in **Ignore rectangles**. For example, `10,20,80,40` blanks a box 80 pixels wide and 40 pixels high starting 10 pixels from the left and 20 pixels from the top. Separate boxes with a semicolon. Masks affect whole-job review and manifest export only. Each rectangle is white on every page of both jobs.

The shared page alignment finds inserted, removed, moved and changed pages. Use **Previous difference** and **Next difference** to step through changes. Select the pink overlay, drag the split between the pages, or inspect both pages with synchronized scrolling. An absent page appears as white. A moved or inserted blank page can therefore have zero changed pixels. Check tentative matches and duplicate pages by hand. Matching images cannot verify a recipient's identity.

**Save HTML report** exports the entire alignment and the selected view, if available. The file may contain private content. **Save first manifest** exports `comparison.ps.json` with fingerprints only. Choose a saved PS or AFP manifest as the second file to review the alignment without a second preview. The paper, resolution and masks must match.

## Manifest version 1

The JSON object contains these fields.

| Field | Value |
|---|---|
| version | 1 |
| format | `ps` or `afp` |
| width and height | Raster dimensions in pixels, e.g. 595 and 842 for A4 |
| dpi | 72 |
| ignore | Ordered list of arrays `[left, top, width, height]`, empty by default |
| sha256 | One lowercase hexadecimal SHA-256 per output page, in order |

Each digest covers uncompressed masked RGBA bytes, four bytes per pixel, left to right and top to bottom on an opaque white background. Use the same raster settings. Different renderers and font substitutions can change individual pixels. A supplied manifest is a claim about a job and carries no proof of origin.

Run over HTTPS or localhost. Each PS input is limited to 10 MB, 10,000 pages, two billion aggregate pixels and 128 non-continuable page replays. A manifest can be at most 1 MB. Comparison holds a single page at a time during hashing. It checks the trailer before reporting success, and reopens the input to display a selected pair. Use the JVM comparison for larger jobs.

Run `node demo/compare-job.test.mjs` for the standalone checks. The demo browser test covers alignment, display modes, masked comparisons, exports and late errors.

For two PostScript jobs, choose an RGB tolerance from 0 to 255. Alignment uses exact fingerprints first. Up to 128 changed pairs are supported in this mode. Each is rendered again and accepted only if every unmasked channel difference stays within the limit. Inserts, moves and removals remain visible. The HTML report distinguishes accepted pairs from exact matches. Fingerprint exchange requires zero tolerance.

With the AFP provider on the JVM classpath, create an A4 comparison manifest using the same masks and dimensions as the viewer.

```sh
java -cp "$CP" io.github.carstenartur.document.analysis.PrintTool manifest afp input.afp --width 595 --height 842 > comparison.afp.json
```
