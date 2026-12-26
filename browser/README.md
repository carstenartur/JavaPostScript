# JavaPostScript for JavaScript and WebAssembly

The npm package is a portable build of the same Java interpreter used for JVM
rendering, not a second hand-written interpreter. The build profile uses
TeaVM 0.17.1 and generates ES modules and WebAssembly GC.

## Build and test locally

From the repository root with Java 25, Maven 3.9+ and Node.js 22+:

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

## API

```js
import { renderSvg, createWasmRenderer } from '@carstenhammer/java-postscript';

const source = '1 0 0 setrgbcolor 0 0 100 50 rectfill';
const options = { width: 100, height: 50, budget: 100000 };
const svg = renderSvg(source, options);

const wasm = await createWasmRenderer();
const sameSvg = wasm.renderSvg(source, options);
```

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
// Serve the package's worker.js, index.js and dist/ together.
worker.postMessage({ id: 1, source, options, engine: 'wasm' });
worker.onmessage = ({ data }) => console.log(data.svg ?? data.error);
```

SVG is generated from the same drawing model. The portable entry point
uses portable sequential/progressive Huffman JPEG decoding, embedded glyf/CFF1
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
The test renders nine small programs on white paper at 72 dpi. It compares
every RGB channel in each 20 × 20 canvas with Ghostscript's raw PPM output.
The fixtures use integer-aligned geometry. They do not measure text hinting,
curved-edge antialiasing or production print fidelity.
