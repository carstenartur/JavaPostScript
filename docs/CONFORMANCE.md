# PostScript Level 3 conformance

Reference: Adobe PostScript Language Reference, third edition (1999).
The TSV is an initial implementation inventory, NOT an exhaustive Adobe operator
list or a conformance percentage. Registered names include constants and delimiters.
No entry is certified verified yet. Missing entries are an initial backlog.

Statuses: missing, partial, implemented-unverified, verified.
Verification requires documented specification semantics, operand variants,
error conditions, boundary cases and differential tests where applicable.
The inventory test prevents registered names from silently escaping tracking.

Full Level 3 claims require an independently reviewed complete reference inventory,
language and graphics semantics, font/image/filter support, resource and VM
behavior, and representative real-document comparisons. Performance claims require
equivalent output and controlled comparisons, not smoke measurements.

## Current tested extensions

- DCTDecode: optional host codec; bounded 8-bit one-/three-/four-component JPEG.
  CMYK and YCCK Adobe APP14 cases are differentially tested. Twelve-bit JPEG
  and full DCT parameter semantics are not supported.
- Flate/LZW prediction: TIFF Predictor 2 and PNG Predictors 10–15, with
  supported packed samples and bounded row state. The remaining filter
  parameter and malformed-stream variants require specification review.
- Path iteration, flattening, reversal, tangent arcs and flatness; exact
  degenerate geometry, path normalization and error conditions require more
  differential cases. CopyPage and graphics restoration are partial.
- Spaced/positioned text, kerning callbacks, character callbacks, Type 3
  encoded strings and metrics. Charpath supports filled Type 1 / host
  outlines; stroked fonts, composite fonts and full cache semantics remain
  open. Setcachedevice2 handles horizontal metrics only.
- PDF 1.4 is an output adapter, not a PostScript operator or PDF interpreter.
  It emits path outlines, device-RGB raster images and masks; no embedded
  fonts, PDF/X, separation preservation or automatic page-device support.

## Extended operators and limits

All 240 initial inventory names are now registered, but none has been
independently certified as fully conforming. The 121 partial entries include:

- Resource categories use execution-local registration and VM undo, named
  keys, status and glob iteration; no external resource search, complete
  built-in categories or global-resource lifetime semantics.
- Stop/stopped handles explicit stop and a defined subset of language errors,
  retaining operands at the failing operator and reporting `$error`. Hard
  interpreter limits are not catchable. Custom errordict handlers and the
  full standardized error/stack semantics are not implemented.
- VM status reports bounded logical allocations, not JVM heap usage or full
  PostScript GC accounting. Packed arrays and deterministic random state
  remain partial.
- Virtual named read/write/append files, run, readline, token, status and
  flushing are host-allowlisted and memory-bounded. No implicit OS filesystem,
  standard device handling, full filter file-position/reset or external
  resource policy. Output is committed at explicit flush/close.
- Page device PageSize and NumCopies, including multi-page PDF using explicit
  device sizes; other keys and device policies are rejected. Clippath uses an
  optional Java2D intersection provider for complex clips.
- Colored/uncolored tiling-pattern fills, Type 2 axial and nested radial Type 3
  shadings with FunctionType 2. Pattern strokes, pattern image masks, shading
  Types 1 and 4–7, other function types and non-nested radial shadings are
  not implemented. Gradients are approximately tessellated, not native
  continuous shadings.
- Composite Type 0 FMapTypes 2, 4 and 5 (single-level descendants), Type 42
  embedded TrueType with explicit host provider, filled charpath; other
  mappings, nesting, CID/CFF, stroked glyph paths, vertical displacements,
  some sfnt padding variants, and font-cache/device variants remain open.
- Portable JS and Wasm GC output shares the core and SVG model. Desktop
  Java2D/ICC/JPEG/TrueType services and general clip intersection are not
  supplied in the browser build; Node JS and Wasm tests verify the portable
  subset. Browser worker termination is recommended for untrusted jobs.

The inventory is not exhaustive. Do not equate name coverage with Adobe
Level 3 compliance.
