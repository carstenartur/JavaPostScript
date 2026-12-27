# Priorities for multiple document inputs and outputs

Review of the AFP and JavaPostScript source trees, 27 December 2026.
This review predates the shared job adapter. The
[portable job implementation](document-core.md#portable-jobs-on-this-branch)
now covers the lifecycle, five capability checks, page and replay limits,
image pixel accounting and band sizing. The portable SVG target and
shared payload accounting cover SVG, raster bands, decoded JPEGs and
selected AFP preview caches. Shared font table and decoder workspace
accounting and semantic events remain open. See [Document Core](document-core.md) for executable
examples and [AFP architecture](https://github.com/carstenartur/AFP/blob/main/docs/architecture.md)
for the current input and resource path.

## What already composes

AFP resolves fields and resources to PageModel. DocumentPage presents
that model as a portable Page. The PostScript interpreter supplies a
PostScriptPage view over its own graphics model. Both implement replay
against Page.Canvas. PdfDocument already implements Page.Sink. RasterPage
consumes the same page contract. The portable core contains font primitives,
JPEG, T.4/T.6, scan conversion and PDF object writing. AFP maintains the
authoritative source tree. JavaPostScript checks its bundled source tree
with scripts/check-document-core.py.

There are two native page boundaries behind the new adapters. AFP's DocumentReceiver
receives an AFP render.PageModel. PostScript's streaming callback receives
a GraphicsModel.Page. Even the method named DocumentReader in AFP exposes
an AFP PageRenderer. DocumentJob sources now wrap those callbacks for applications. The Page contract explicitly borrows resources during replay.
Queuing these views for asynchronous delivery needs an ownership policy.

## Recommended sequence

1. **Make a full job portable.** Put a small synchronous source adapter next
   to each interpreter. Feed Page.Sink and expose document start, successful
   completion and failure in a common driver. Preserve caller ownership of
   streams. Finish a PDF exactly once on success. On failure discard partial
   output and release the cursor. Keep the existing APIs as adapters. Test
   both inputs with identical PDF, raster and diagnostic sinks including a
   sink that fails on page two. Enforce the package boundary with dependency
   tests. Avoid new dependencies on desktop graphics in portable code.
2. **Specify what each output can represent.** Define capability enquiries
   for gradients, clips, interpolation, glyph runs, alpha and print paint.
   Name the policy at job creation. An unsupported operation either fails
   or uses a recorded fallback selected by the caller. Report the affected
   page and primitive. Start with a portable SVG sink alongside the existing
   SVG paths. Compare its geometry, text and pixels on both inputs before
   replacing either path. Test PDF/A separately with veraPDF and check
   rendering independently. Successful validation alone says nothing about
   character placement or lost marks.
3. **Share accounting and resource lifetimes.** Adapt AFP's DocumentBudget,
   ResourceRegistry and RasterCodecRegistry contracts to neutral interfaces.
   Charge decoded pixels, path segments, font tables, caches and temporary
   bands. Separate per-page work from retained job state. Enforce an
   aggregate limit before allocating. Never conflate PostScript VM units,
   Java heap, Wasm memory and process PSS. Leave AFP resource scope, IOCA
   interpretation, PostScript save/restore and executable filters with the
   corresponding input adapter. Test cancellation, oversize resources,
   cache eviction, borrowed page lifetimes and independent parallel jobs.
4. **Separate meaning from appearance.** Carry optional Unicode text,
   positions, source identifiers and logical relationships as separate
   events. Preserve the visual glyph path when mapping is uncertain. Start
   with AFP's SemanticDocumentReader and DocumentReceiver. Only propagate
   structure that the source supplies. Verify reading order and text
   extraction separately from raster fidelity. Structured exports such as
   XSL-FO need this information.
5. **Add one input at a time.** Use a bounded PDF input subset to exercise
   the shared font, stream, image and graphics contracts, followed by PCL
   when a representative corpus is available. Specify the accepted feature
   set, external-resource policy and unsupported cases first. Keep binary
   framing, grammar and execution local to each source. A common grammar
   for AFP, PostScript and PDF would obscure their distinct semantics.

## Regression matrix

| Question | Required evidence |
| --- | --- |
| Can a new sink consume both inputs? | Same sink implementation and no input-package imports |
| Can a new reader reuse every sink? | Replay the same primitive fixtures through each sink on JVM and in Chromium |
| Are checkouts compatible? | Same pinned core tree or binary and one combined classpath test |
| Is output faithful? | Independent reference per input, stable thresholds, all pages, trailing output check |
| Is navigation correct? | Compare forward, restart, repeat and restored views of the same pages |
| Is memory bounded? | Long job and pathological single page, sampled PSS, allocation profile and live resource counts |
| Is a document printable or searchable? | Independent PDF/A validation plus separate font, text and print-policy checks |

An AFP-versus-PostScript rendering agreement can identify adapter differences.
Shared raster code can also produce identical errors. Use a printer or an
independent AFP renderer for AFP and Ghostscript for PostScript. Report
blank reference pages alongside the unchanged nonblank regression gate.
