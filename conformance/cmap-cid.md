# CMap and CID operator review

The mapcid programs are original MIT fixtures based on Adobe PLRM third
edition §§5.11.3–5.11.5, 8.2 and Appendix A, and Technical Note 5014.
They exercise composefont, the 23 CIDInit names and three BitmapFontInit
names in LanguageLevel 3. StartData here belongs to CIDInit. FontSetInit
has a separate binding and scope.

* Map construction and inheritance cover single codes, intervals, name
  arrays, multiple descendants, inherited range overrides, missing contexts,
  bad pairings and invalid lengths. Matrix and rearrangement tests check
  adjusted advances, implicit preservation of the first font and bad indices.
* Explicit Level 3 decoding compares each byte of a codespace independently.
  Invalid input selects a substitute and consumes the shortest code with the
  longest matching prefix, bounded by the remaining input. Compatibility
  mode retains its invalid-code error. CMapCodespaceTest covers truncation,
  four-byte bounds and holes. ParameterAndIndexTest checks indexed search.
* Font selection covers strings, names and dictionaries, procedural CIDs,
  Type 3 forwarding, nested composite selectors and substitutions. Type 0
  GlyphDirectory arrays and dictionaries support incremental changes. Tests
  distinguish absent glyphs, explicit notdef mappings and CID zero.
* Filtered streams exercise binary and hex StartData with identical bytes
  supplied to compiled and streaming jobs. CidDataTest checks incomplete
  payloads and offsets. Bitmap probes check insertion, removal, missing
  glyph fallback, invalid bounds and invalid font operands.

The JVM and both TeaVM targets run the same 56 predicates. The external
Ghostscript 10.05.1 comparison agrees on 25. The 31 differences comprise
15 invalid construction or operand cases (including removal bounds and CID
overflow), three StartData probes, four bitmap operations, two rearrangements,
two incremental fonts and five mapping cases (multibyte, nested, box, prefix
and notdef). The fallback probe also uses the bitmap procedure set.

Ghostscript prints an unsupported rearrangement diagnostic and rejects
several synthetic resources. It accepts some malformed contexts rejected by
this interpreter. The byte-box and prefix cases use PLRM pp. 388–390 as
their oracle. Other differences warrant independent cross-checks. The
[composite and CID review](font-traversal.md) adds coverage of nested
modal parents, compact CID font sets and transformed bitmap fallback. The implementation retains job budgets
and the 10,000-range and 16-level nesting limits.
