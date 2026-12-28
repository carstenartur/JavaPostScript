# Document inputs and outputs

JavaPostScript and AFP share a portable page contract. The
[portable job implementation](document-core.md#portable-jobs) connects
each input adapter to PDF, raster and SVG output. The shared layer works
with drawing operations. Each interpreter retains its own input grammar,
resource rules and execution state.

## Input adapters

AFP resolves fields and resources to PageModel. DocumentPage presents
that model as a portable Page. The PostScript interpreter supplies a
PostScriptPage view over its own graphics model. Both implement replay
against Page.Canvas. PdfDocument implements Page.Sink. RasterPage
consumes the same page contract. The portable core contains font primitives,
JPEG, T.4/T.6, scan conversion and PDF object writing. AFP maintains the
authoritative source tree. JavaPostScript checks its bundled source tree
with scripts/check-document-core.py.

The native AFP callback receives an AFP page model. The PostScript
callback receives a `GraphicsModel.Page`. The two `DocumentJob` sources
adapt these callbacks to the same synchronous interface. A page borrows
its resources during replay. Keeping a page reference after the callback
does not transfer ownership of its buffers.

## Output contracts

- **Lifecycle.** The caller owns the input and output streams. A job
  reports successful completion or failure. Partial output from a failed
  job is unsuitable for delivery.
- **Capabilities.** A target reports supported operations. Unsupported
  features can fail with page context. The shared SVG target implements
  a portable subset. The dedicated PostScript renderer handles additional
  operations. The [SVG comparison](svg-comparison.md) documents the test scope.
- **Resource accounting.** Job limits cover page count, replay work, image
  pixel visits and raster bands. Shared accounting covers selected buffers
  including SVG, raster bands and decoded JPEG payloads. PostScript VM
  units, Java heap, Wasm memory and process RSS measure different things.
  The shared budget does not bound total process memory.
- **Semantics.** Page replay records appearance. It does not imply a
  reading order, Unicode mapping or an accessible logical structure.
  Text extraction and archival conformance require separate checks.

The [AFP architecture](https://github.com/carstenartur/afp/blob/main/docs/architecture.md)
describes the AFP resource path. The [PostScript architecture](../ARCHITECTURE.md)
covers the execution model, filters and device-specific behavior.

## Interpreting regression results

| Question | Evidence |
| --- | --- |
| Can a sink consume both inputs? | Same sink implementation and no input-package imports |
| How is reader compatibility checked? | Replay of identical primitive fixtures on the JVM and in Chromium |
| Are checkouts compatible? | Same pinned core tree or binary and one combined classpath test |
| Is output faithful? | Independent reference per input, stable thresholds, all pages, trailing output check |
| Is navigation correct? | Agreement across forward, restarted, repeated and restored views of the same pages |
| Is memory bounded? | Long job and pathological single page, sampled PSS, allocation profile and live resource counts |
| Is a document printable or searchable? | Independent PDF/A validation plus separate font, text and print-policy checks |

An AFP-versus-PostScript rendering agreement can identify adapter differences.
Shared raster code can also produce identical errors. Use a printer or an
independent AFP renderer for AFP and Ghostscript for PostScript. Report
blank reference pages alongside the unchanged nonblank regression gate.
