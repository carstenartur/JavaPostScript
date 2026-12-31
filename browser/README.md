# JavaPostScript for JavaScript and WebAssembly

The npm package is a portable build of the same Java interpreter used for JVM
rendering, not a second hand-written interpreter. The build profile uses
TeaVM 0.17.1 and generates ES modules and WebAssembly GC.

## Install the browser package

```sh
npm install --save-exact @carstenhammer/java-postscript@0.1.0-alpha.6
```

The 0.1.0-alpha.6 npm package provides the JavaScript and Wasm engines.
The optional [Java plugins for FOP and ImageIO](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.6)
are separate downloads for JVM applications.

The CIDFontType 0 reader checks the payload length. In Hex
`StartData`, terminate the payload with `>` and give its decoded byte count.
A single final hex digit is padded with a zero. See the
[CID review](https://github.com/carstenartur/JavaPostScript/blob/v0.1.0-alpha.6/docs/CID-PROVENANCE.md)
and [AI development disclosure](https://github.com/carstenartur/JavaPostScript/blob/v0.1.0-alpha.6/AI-DEVELOPMENT.md).

Use `@carstenhammer/java-postscript@alpha` to follow the alpha channel.
The JavaScript and WebAssembly GC renderers share the same SVG API.

## Build and test locally

TeaVM compiles the reachable code from the versioned MIT Document Core modules.
From the repository root use Java 25, Maven 3.9+ and Node.js 22+.

```sh
mvn -Pbrowser -DskipTests package
cd browser
npm ci
npm run copy
npm test
npx playwright install chromium
npm run test:browser
npm pack
```

The browser test serves the actual generated ES-module and Wasm files over
HTTP and inspects rendered Canvas pixels in Chromium. Set
`CHROMIUM_EXECUTABLE` to an existing compatible binary to avoid a download.
Playwright is only a development dependency, not included in the npm archive.

The generated npm archive installs locally with `npm install /path/to/archive.tgz`.
No registry publication is part of these commands. The Wasm and JS products
are generated, not committed. The source and release archive carry separate
license and third-party notice files.

<a id="convert-eps-to-pdf-in-the-development-build"></a>

## Convert EPS to PDF

Install version 0.1.0-alpha.6 or build this checkout first.
For Node use `readFile` from `node:fs/promises`. For a browser file picker
use `new Uint8Array(await file.arrayBuffer())` as input.

```js
import {readFile, writeFile} from 'node:fs/promises';
import {inspectEps, convertEpsToPdf} from '@carstenhammer/java-postscript';
const source = await readFile('figure.eps');
const {offset, viewport, preview} = inspectEps(source);
console.log(offset, viewport, preview?.format);
const pdf = await convertEpsToPdf(source, {engine: 'wasm', budget: 1_000_000});
await writeFile('figure.pdf', pdf);
```

The default engine is `js`. The async helper caches one Wasm instance per
module on demand. An explicit `createWasmRenderer(bytes)` supplies a synchronous
`convertEpsToPdf(source, {budget})` on that instance. Conversion executes on the
calling thread. For a responsive browser use the package worker with
`{id, operation:'epsToPdf', source, engine, options:{budget,fonts}}`. It transfers
`{id,pdf}` or reports `{id,error}`. Terminate the worker to cancel.

For a standard font referenced by name only, pass an explicit local file
using the [same mapping as SVG](#supply-a-host-font). For example, to map
Helvetica to a compatible sfnt in Node, use

```js
const fonts = {Helvetica: await readFile(process.env.POSTSCRIPT_SANS)};
const pdfWithText = await convertEpsToPdf(source, {engine: 'wasm', fonts});
```

The mapping belongs to one conversion. A missing font raises an error.
Embedded Type 3 and Type 42 fonts do not need a local replacement.
Check glyph geometry before relying on any substitute for print.

Inputs are Latin-1 text or bytes. DOS EPS needs bytes. A file may contain up
to 16 MiB including the preview and up to 1,000,000 program bytes. Inspection
validates DSC and returns borrowed byte views without executing the program.
Copy views before transferring their buffer. Conversion uses the declared
HiResBoundingBox or BoundingBox, at most 14,400 pt per side, up to 1,000,000
steps and 32 MiB of vector PDF. Unsupported syntax or missing bounds rejects
the promise. No preview codec runs. See the [examples](../examples/eps/README.md).

## Reuse a profiled Wasm converter

For batch conversion import the dedicated EPS entry point. This avoids
loading the generated JavaScript interpreter beside the Wasm engine.
The package exports this module as `@carstenhammer/java-postscript/eps`.

```js
import {createEpsConverter} from '@carstenhammer/java-postscript/eps';
import {readFile, writeFile} from 'node:fs/promises';
const rgb = await readFile('press-to-screen.rgb');
const convert = await createEpsConverter({cmykTable:{grid:16,rgb}});
for (const name of ['figure','legend']) {
  await writeFile(name+'.pdf',convert(await readFile(name+'.eps')));
}
```

Generate the table using [the sampling tool](../scripts/sample-cmyk.py)
with the desired CMYK source and RGB destination profiles. The converter
copies it once at creation. Reuse that converter for all jobs with the
same profiles. Each call creates a new interpreter with its own budget and
optional fonts. Drop the converter to release its Wasm instance. The PDF
contains RGB output and does not preserve separation plates. With no table
the existing unprofiled approximation remains in effect.

<a id="raster-navigation-in-the-development-build"></a>

## Raster navigation

The npm API exposes `openRasterDocument` for JavaScript and Wasm GC.
Use a dedicated worker per active JS module or Wasm instance. The renderer
returned by `createWasmRenderer()` accepts the same options in its
`openRasterDocument` method.

```js
import { openRasterDocument } from '@carstenhammer/java-postscript';

const job = openRasterDocument(source, {
  columns: 5100, rows: 6600, dpi: 600, checkpointUnits: 4000000
});
try {
  for (const number of [2, 1, 2]) {
    const status = job.select(number);
    for (let top = 0; top < 6600; top += 192) {
      const rgba = job.readBand(top, Math.min(192, 6600 - top));
      draw(number, status, top, rgba);
    }
  }
} finally {
  job.close();
}
```

Supply a byte string or Uint8Array up to one million bytes. This API
uses the module's raster defaults. For host fonts or larger trusted jobs
use the raw API. Each read returns owned RGBA bytes, with a limit of
four million pixels per call. Selection starts at page one. The result
is start, resume, repeat or restore. A failed selection closes the job.
Call finish() after the expected final page to verify EOF and release it.
It returns false for unexpected extra output.

The checkpoint allowance defaults to zero. A positive value up to four
million logical VM units enables one optional saved position on backward
seeks. If eligible, the later cursor and its page move to the saved slot.
Returning there or beyond consumes that cursor. The first backward seek
still executes the earlier pages. A refused checkpoint falls back to replay.
Use dropCheckpoint() to free the extra state. This limit does not bound
actual heap bytes, decoded resources or output buffers.

## Raw module exports

For a multipage viewer call `openRasterJob(source, budget, widthPx, heightPx, dpi)`
once per document and worker. Select each one-based page with
`selectRasterPage(number)` before reading its bands. Forward requests can
reuse the interpreter. A backward seek starts again. Release the job with
`clearRasterPage()` in a finally block. See the [complete job example](../docs/document-core.md#forward-page-navigation).

The generated target/browser modules provide openFirstRaster,
openRasterPage, openRasterJob, selectRasterPage, finishRasterJob,
copyRasterBand, clearRasterPage, exportRaster and
renderVectorPdf. These are lower-level entry points separate from the
npm SVG wrapper below. Use the [raw module guide](../docs/document-core.md)
for packed RGBA layout, font setup, program limits and PDF/A validation.
The selected-page API executes earlier pages to preserve definitions.
Always clear the cached page after use.

## API

```js
import { renderSvg, createWasmRenderer } from '@carstenhammer/java-postscript';

const source = '1 0 0 setrgbcolor 0 0 100 50 rectfill';
const options = { width: 100, height: 50, budget: 100000 };
const svg = renderSvg(source, options);

const wasm = await createWasmRenderer();
const sameSvg = wasm.renderSvg(source, options);
```

Both SVG methods accept an optional `languageLevel` of 1, 2 or 3. For example,
`wasm.renderSvg(source, {...options, languageLevel: 2})` makes Level 3 names
unavailable for that job. Omit the option for compatibility with earlier
packages. The [profile notes](../COMPATIBILITY.md) describe scope and limits.

Both methods accept a string or raw `Uint8Array`. Bytes are preserved for
streaming `currentfile` data. Bounds are supplied by the caller in points.
The Wasm loader accepts an optional URL or fetched binary. Serve assets over
HTTP using the appropriate MIME type (`application/wasm` for the module).
WebAssembly GC needs a supporting browser/runtime; the JavaScript backend
provides a fallback without requiring Wasm GC.

Use a module worker for long or untrusted jobs, so that the host can terminate
the worker independently of the interpreter budget:

```js
const worker = new Worker(new URL('./worker.js', import.meta.url), { type: 'module' });
// Serve worker.js, index.js, eps.js, navigation.js and dist/ together.
worker.postMessage({ id: 1, source, options, engine: 'wasm' });
worker.onmessage = ({ data }) => console.log(data.svg ?? data.error);
```

SVG is generated from the same drawing model. The portable entry point
uses portable sequential/progressive Huffman JPEG decoding, embedded glyf/CFF1/CFF2
unhinted outlines and TTC face selection, polygon intersection (concave contours and holes,
flattened curves), bounded stroke outlines and nominal hairlines, and analytic function,
axial/radial, Gouraud and Coons/tensor mesh shading rasterization (including CMYK approximation). Desktop host standard-font
metrics, ICC conversion, exact curve/stroke precision and unsupported JPEG
coding modes require additional providers. Embedded native Type 1 and supported Type 3 glyphs, paths, color,
images and filters available in the portable core can be used. The result is a single explicit
viewport, rather than a complete browser print system. The input and step
limits prevent common runaway loops but are not a complete security sandbox;
use workers/timeouts and application-level resource limits.

See the repository conformance inventory for the supported PostScript subset.

For a direct raster comparison, install Ghostscript on PATH and run
`POSTSCRIPT_GS_REFERENCE=1 npm run test:browser` after building both engines.
The test renders 51 small cases on white paper at 72 dpi. It compares
every RGB channel in each 20 × 20 canvas with Ghostscript's raw PPM output.
The fixtures use integer-aligned geometry. They do not measure text hinting,
curved-edge antialiasing or production print fidelity.

The mask interpolation case also checks the expected bilinear coverage
at pixel centers. Ghostscript can ignore the interpolation hint and draw
a hard edge. The test records the difference and requires the same solid
regions and the requested ramp. Pass `maskSampling: "nearest"` to match
the hard edge on ImageType 3 masks. This leaves color interpolation alone.
The default `"honor"` follows the mask hint. Both modes are compared.

## Supply a CMYK display table

By default, the portable core approximates device CMYK. To use your own
conversion, sample local input and output ICC profiles with Pillow and
LittleCMS. The relative colorimetric conversion uses black point compensation.
From the repository root, run

```sh
python3 scripts/sample-cmyk.py input-cmyk.icc display-rgb.icc display.rgb
```

Supply the resulting bytes in the render options for JS, Wasm GC or the worker.

```js
const rgb = new Uint8Array(await (await fetch('./display.rgb')).arrayBuffer());
const svg = renderSvg('0 0 0 1 setcmykcolor 2 3 10 8 rectfill', {
  width: 20, height: 20, cmykTable: { grid: 16, rgb }
});
```

Each axis has 2–21 evenly spaced nodes. Each entry is an unsigned RGB
triplet, with K varying fastest, then Y, M and C. The default 16-node grid
takes 196608 bytes. The interpreter interpolates between the 16 neighboring
samples in four dimensions. Results between nodes approximate the ICC
transform. Neither profiles nor display tables are bundled. Supply the
same profiles used by Ghostscript for comparison. Set POSTSCRIPT_CMYK_TABLE
to the absolute path of a 16-node table for the four extra reference cases.

## Map standard Latin fonts

For EPS that names Helvetica, Times or Courier without embedding a font,
the npm package provides an optional mapping for twelve URW Base 35
OpenType faces. This Node example uses a locally installed Nimbus Sans
font. The package does not include font files.

```js
import {readFile, writeFile} from 'node:fs/promises';
import {standardLatinFonts, createEpsConverter} from '@carstenhammer/java-postscript/eps';
const directory = '/usr/share/fonts/opentype/urw-base35/';
const file = 'NimbusSans-Regular.otf';
const fonts = standardLatinFonts({[file]:await readFile(directory+file)});
const convert = await createEpsConverter();
await writeFile('figure.pdf',convert(await readFile('figure.eps'),{fonts}));
```

The same map works with renderSvg and convertEpsToPdf. The mapping
uses NimbusSans for Helvetica, NimbusRoman for Times and NimbusMonoPS
for Courier. Supply Regular, Bold, Italic or BoldItalic files by basename.
Italic maps to Oblique for Helvetica and Courier. Missing styles stay
unmapped. The helper borrows byte arrays and validates names. Font
decoding and size checks take place when rendering. A host may override
an entry explicitly, for example `{...fonts, Helvetica: licensedBytes}`.
No fonts are distributed or resolved from paths in the document. Font
substitution can still change metrics and glyph contours.

## Supply a host font

Pass a local sfnt as a Uint8Array under its exact PostScript name. The
renderer uses the same bytes in JavaScript, WebAssembly and workers.
No request for a font is made by the document. For example, given an
authorized local font file selected in an HTML file input:

```js
const fonts = { Helvetica: new Uint8Array(await file.arrayBuffer()) };
const svg = renderSvg('/Helvetica findfont 14 scalefont setfont 2 6 moveto (Hello) show',
  { width: 80, height: 24, fonts });
```

Names accept up to 128 ASCII letters, digits and characters from `._+-`.
Use up to 16 fonts, each at most 1,000,000 bytes and 4,000,000 bytes in
total. The host provider reads Unicode cmap formats 0, 4, 6, 10, 12 and 13 and maps byte
values to U+0000 through U+00FF. It does not implement arbitrary font
re-encoding, shaping, kerning or hinting. Substitutes can change text
metrics. No system font is distributed with this package.

For a second, document-level browser test, use the five EPS files generated
by the JVM corpus profiles in target/corpus. Set POSTSCRIPT_SANS and
POSTSCRIPT_SERIF to local font paths for Helvetica and Times-Roman.
Run `POSTSCRIPT_EPS_CORPUS=1 npm run test:browser` in browser/. The reference
uses Ghostscript at 72 dpi with 4-bit text and graphics antialiasing and
the normalized RGB error limits from GhostscriptIT. The local rehearsal
used Liberation Sans Regular and Liberation Serif Regular.

### Shared SVG output

Both raw TeaVM modules export a [portable multipage SVG callback](../docs/document-core.md#shared-svg-output).
It uses the common AFP and PostScript output profile. The typed npm
`renderSvg` entry point uses the dedicated PostScript SVG renderer.
