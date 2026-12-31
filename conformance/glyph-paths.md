# Named glyphs, outlines and root fonts

Based on Adobe PLRM third edition, chapters 5 and 8 (charpath, glyphshow
and rootfont), and Appendix A. All probes and example fonts are original.
The shared fixtures use the outline prefix.

* Type 3 glyphshow calls BuildGlyph directly or searches Encoding for a
  BuildChar code, falling back to .notdef. The tests distinguish missing
  names, missing fallback, missing position and invalid operands.
* Type 3 charpath collects filled paths and optionally expands strokes.
  The builder applies the font and graphics transforms once. Tests check
  advancement, preservation of earlier marks, absence of paint and the
  Level 1 trailing move in pathbbox.
* Composite traversal exposes the root font separately from the active
  descendant. Selection and graphics restoration tests cover callbacks.

The review covers supported font mappings. Bitmap masks do not supply
vector contours. Native stroked fonts, arbitrary nested builders and
platform-specific glyph availability remain limitations.
