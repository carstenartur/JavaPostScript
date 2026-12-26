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
  and full DCT parameter semantics are not supported. An independent portable
  baseline decoder supports single interleaved 8-bit Huffman scans and is
  tested against the JDK decoder. Progressive/multi-scan decoding remains
  a desktop capability; chroma interpolation and IDCT rounding can differ.
- Flate/LZW prediction: TIFF Predictor 2 and PNG Predictors 10–15, with
  supported packed samples and bounded row state. The remaining filter
  parameter and malformed-stream variants require specification review.
- Path iteration, flattening, reversal, tangent arcs and flatness; exact
  degenerate geometry, path normalization and error conditions require more
  differential cases. CopyPage and graphics restoration are partial.
- Spaced/positioned text, kerning callbacks, character callbacks, Type 3
  encoded strings and metrics. Charpath supports filled Type 1 / host
  outlines including supported nested composite mappings. Stroked fonts and
  full cache semantics remain open. Type 3 setcachedevice2 supports WMode 1
  advance and vertical origin displacement.
- PDF 1.4 is an output adapter, not a PostScript operator or PDF interpreter.
  It emits path outlines, device-RGB raster images and masks, and native
  Gray/RGB axial and radial shadings; no embedded
  fonts, PDF/X, separation preservation or automatic page-device support.

## Extended operators and limits

All 240 initial inventory names and two additional file-position operators
are registered (242 tracked names, 123 partial), but none has been
independently certified as fully conforming. The partial entries include:

- Resource categories use execution-local registration and VM undo, named
  keys, status and glob iteration. Non-Font global registrations survive local
  restore and local entries shadow them; no external resource search, complete
  built-in categories, or global FontDirectory semantics.
- Stop/stopped handles explicit stop and a defined subset of language errors,
  retaining operands at the failing operator and reporting `$error`. Hard
  interpreter limits are not catchable. Explicit custom errordict handlers
  and opt-in operand/dictionary stack snapshots are supported; default handler
  inventory, execution stack snapshots and full standardized semantics remain open.
- VM status reports bounded logical allocations, not JVM heap usage or full
  PostScript GC accounting. Packed arrays and deterministic random state
  remain partial.
- Virtual named read/write/append files, run, readline, token, status and
  flushing are host-allowlisted and memory-bounded. No implicit OS filesystem,
  standard device handling, full filter file-position/reset or external
  resource policy. Virtual read files support seek/position; output is committed
  at explicit flush/close.
- Page device PageSize and NumCopies, including multi-page PDF using explicit
  device sizes; other keys and device policies are rejected. Clippath uses an
  optional Java2D intersection provider for complex clips and a portable
  convex polygon intersection provider for the browser.
- Colored/uncolored tiling-pattern fills and binary pattern image masks;
  pattern strokes with the Java2D stroke-outline provider (non-hairline).
  Gray/RGB Type 2 axial and Type 3 radial shadings use a native PDF shading
  dictionary and an analytic, bounded raster fallback for Java2D/SVG.
  FunctionTypes 0 (one-dimensional linear sampling), 2 and 3 are implemented.
  CMYK still uses the profiled nested/axial tessellation fallback; mesh and
  function-based shadings (Types 1 and 4–7), other function variants, complete
  boundary cases and exact stroke-adjustment semantics remain open.
- Composite Type 0 FMapTypes 2, 4 and 5 including nesting, Type 42 embedded
  glyf-based TrueType (portable unhinted outlines and desktop host provider),
  filled charpath, and vertical Type 3 cache-device metrics. Other FMapTypes,
  CID/CFF, font collections, stroked glyph paths, variable fonts, some sfnt
  padding variants, and full font-cache/device semantics remain open.
- Portable JS and Wasm GC output shares the core and SVG model. Actual Chromium
  tests cover JavaScript/Wasm/worker, canvas pixels, binary input, TrueType,
  shading, convex clipping and baseline JPEG. Desktop standard-font metrics,
  general clip/stroke geometry, ICC color management, and progressive/multi-scan
  JPEG remain unavailable in the portable browser entry point. Browser worker
  termination is recommended for untrusted jobs.

The inventory is not exhaustive. Do not equate name coverage with Adobe
Level 3 compliance.
