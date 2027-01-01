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

## Adobe checks and independent comparison

The JVM and both TeaVM targets run 56 mapcid predicates. Ghostscript
10.05.1 agrees on 30. The remaining 26 consist of 15 invalid construction
or operand cases, a malformed StartData call, two rearrangements, two
incremental glyph directories and six mapping cases (multibyte, nested,
byte box, prefix, notdef and missing bitmap fallback).

The [five isolated probes](operator-probes.tsv) pass on both JVM and
Ghostscript. They separate the following questions.

* TN 5014 pp. 75–76 assigns the same CID to every code in a notdef
  interval. The singleton gives 11. Both endpoints in the isolated
  interval give 7. When both blocks occur together the reference
  gives 11, 7 and 10 for 01, 02 and 05. The specified sum is 25.
* TN 5014 pp. 77–79 identifies the template as component zero. The
  registration probe checks FontDirectory. Rendering a borrowed glyph
  is a separate test. Ghostscript reports unsupported rearrangement
  when exercising the replacement cases.
* PLRM §8.2 removeglyphs removes both endpoints and tolerates absent
  CIDs. Empty and populated intervals exercise the operator directly.
  The original bitmap comparison subsequently failed while loading
  Identity-H. A local CMap now lets both engines measure the fallback
  advance. The reversed interval must still raise rangecheck.

TN 5014 §7 limits each of the seven mapping block kinds to 100 entries.
[CMapBlockTest](../src/test/java/io/github/carstenartur/postscript/CMapBlockTest.java)
checks 100, rejection of 101, recovery and a second block. The independent
10,000-range budget and the more permissive compatibility profile remain.

For Type 0 CIDFonts, StartData and direct registration now use the same
Level 3 structural checks and FID installation. The four incremental and
streamed fixtures supply the common entries, offset information and FDArray
required by PLRM Tables 5.12–5.14. When FontMatrix is absent, registration
sets the parent scale to 0.001 and scales each distinct FD matrix by
1000 (p. 375). [CidRegistrationTest](../src/test/java/io/github/carstenartur/postscript/CidRegistrationTest.java)
checks aliasing, invalid drafts and single-set advances. Glyph programs
and binary offsets can still fail when an individual glyph is accessed.
