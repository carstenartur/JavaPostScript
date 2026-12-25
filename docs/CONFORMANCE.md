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

- DCTDecode: optional host codec; bounded 8-bit one-/three-component JPEG.
  Explicit ColorTransform 0/1 and default handling; four-component streams,
  twelve-bit JPEG and full DCT parameter semantics are not supported.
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

Remaining initial inventory gaps include resource lookup/registration,
page devices, clipping-path extraction, patterns/shadings, standard error
and stopped semantics, VM accounting and bounded file/host-I/O policy.
The inventory is not exhaustive. Do not equate name coverage with Adobe
Level 3 compliance.
