# Local EPS adapters

These are integration examples in this checkout. Neither requires changes
to an upstream installation to run the tests. Build the browser package
first. Replace the relative browser import with the package name when
using a release that includes the EPS helpers.

For named fonts that the EPS omits, supply the optional `fonts` map as
described in the [browser API](../../browser/README.md#supply-a-host-font).
Use `withEpsFigures(files,{fonts})` or `previewEps(blob,img,failed,{fonts})`.
The original is never used to choose a file path on the host.

## GlyphTeX

[GlyphTeX issue 46](https://github.com/kanakkholwal/glyphtex/issues/46)
describes importing EPS figures. In the compile worker, adapt the
`{name, text?, data?}` files just before mounting them.

```js
import {withEpsFigures} from './glyphtex.mjs';
const files = await withEpsFigures(request.files, {engine:'wasm', signal});
mountDocument(engine, mounted, request.docId, files);
```

This converts each EPS in memory and keeps its original. It adds a sibling
PDF for extensionless references. In the compile copy, literal single-line
`\includegraphics[width=5cm]{plots/a.eps}` becomes a PDF reference.
Use project-relative names. Embedded macros, verbatim content and TeX
category code changes require a TeX-aware integration. An existing output
name, invalid path or conversion failure stops the import before mounting.
An abort signal is checked between conversions. Terminate the compile
worker to interrupt a running program.

## REANA

[REANA UI issue 327](https://github.com/reanahub/reana-ui/issues/327)
motivates a preview of a workflow file. Feed the original Blob returned by
the workflow client to an image component. A React effect can dispose of the
worker and object URL when the user changes files.

```js
import {previewEps} from './reana.mjs';
useEffect(() => {
  if (!file || !image.current) return;
  setError(null);
  try {
    return previewEps(file, image.current, error => setError(error.message));
  } catch (error) {
    setError(error.message);
  }
}, [file]);
```

Use a dedicated `<img ref={image} alt={fileName} />` and retain the original
download action on errors. The worker receives only bytes. It renders to
SVG using DSC bounds, a 250,000-step limit and a five-second timeout.
The SVG is displayed as an image. No generated markup joins the page DOM.
Use trusted files in an isolated environment. The timeout cannot bound
browser-wide memory use.

Run `node examples/eps/test.mjs` after fetching the external corpus.
The Chromium suite in `node vscode/test.mjs` also exercises the preview.
