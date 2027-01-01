# Interactions between font dictionaries, programs and text operators

The references are the [PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§5.1–5.11, §8.2 (StartData), Tables 5.2, 5.3, 5.6 and 5.9, and
Appendices A and E. For the CFF1 and Type 2 byte encodings see Adobe
Technical Notes 5176 and 5177. The fontcase programs are original inputs.
The CFF tests wrap the two synthetic faces from
[FontSetInitTest](../src/test/java/io/github/carstenartur/postscript/FontSetInitTest.java)
in executable SubFileDecode streams so that each engine reads the same bytes.
The test IDs are shared across the JVM, JavaScript and Wasm GC suites.

## Evidence by feature

* **Font dictionaries and base formats.** See [registration](font-registration.md).
  The Type 1 test has no FontName. CharStrings still supplies its advance and
  path. A malformed glyph, a missing Private dictionary, the wrong kind of sfnts,
  an unsupported level and a Type 2 dictionary with indices but no CFF program
  fail separately. A dual Type 3 builder gives advances of 3 at Level 1
  (BuildChar) and 5 at Levels 2 and 3 (BuildGlyph). The additional formats
  in §5.8 enter at Level 3. The Level 1 and 2 base-format checks require
  rejection of Types 2, 14 and 42 alongside working Types 1 and 3.
* **Encoding, selection and derivation.** The original and reencoded Type 3
  font map byte 65 to different names, with widths 3 and 7. A chained scale
  and rotation changes the second vector to (0, 14). The original encoding,
  the copied encoding and the derived FontMatrix are inspected separately.
  See [matrix and allocation tests](font-derivation.md). For missing names,
  Type 1 and CFF use the embedded .notdef description. The explicit profiles
  give host fonts a blank .notdef with advance zero unless Metrics specifies
  another width. The compatibility profile keeps its byte fallback.
  The Type 42 test compares a missing code with a direct .notdef selection.
* **Appendix E.** The [repertoire tests](font-repertoire.md) check both
  display support and visible paths across all resolved Latin faces.
* **Font programs.** See [builders and stroke expansion](font-builders.md)
  for nested procedures, subroutine replacement and eviction.
* **Text and metrics.** The path and point tests combine a reencoded glyph,
  callback changes of font, charpath and a second show. Pixel samples check
  the two glyph origins and blank space between them. The original font
  must be restored after kshow and cshow. Metrics arrays alter both
  components of a Type 1 advance. See [positioning](text-positioning.md),
  [callbacks](text-callbacks.md) and [outlines](glyph-paths.md).
  These rows cover the supported outline formats. They do not establish
  support for arbitrary Metrics2 or CDevProc procedures.
* **Identifiers and cache.** This job-local cache never shares glyphs between
  distinct font dictionaries solely because UniqueID or XUID matches.
  This conservative policy does not need to trust the ID registry. Both
  entries survive derivation. Private numbers, both ends of the 24-bit
  range, redefinition, mismatched programs with equal IDs and VM restore
  exercise isolation. Deliberate ID collisions are a robustness test.
  The mask tests check rotations, reuse, disabled admission and restore.
  [FontIntegrationTest](../src/test/java/io/github/carstenartur/postscript/FontIntegrationTest.java)
  exercises 202 different scales, saturates the 200-pair limit, and
  compares advances with caching disabled. The host can decline new entries.
  See [cache limits](font-parameters.md), [cache usage](cache-status.md)
  and [cache devices](glyph-cache.md). Compression and eviction strategies
  are device choices.
* **FontSetInit.StartData.** The loader reads precisely 89 bytes, leaves
  the following 77 available to the scanner and removes the ProcSet from
  the dictionary stack. A numeric key and a name both work independently
  of the face names. The CFF tests check individual lookup, derivation and
  outlines. Physical EOF before the declared count produces ioerror.
  A short but fully delivered CFF payload produces invalidfont. Neither case
  publishes a partial resource. The three-operand form validates its operands
  and reports invalidfont for an unavailable Chameleon master. Tests include
  missing operands and a noninteger count. This host loads in-memory CFF1
  streams. It does not offer a resource file system.

* **Composite fonts and CID.** See [composite and CID traversal](font-traversal.md)
  for mixed mappings, bitmap substitution and compact CID resources.

## Predefined CFF1 charsets and encodings

The source of the numeric assignments is Adobe Technical Note
[5176, The Compact Font Format Specification](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5176.CFF.pdf),
4 December 2003, §§10, 12 and 13 and appendices A–C. The implementation
generates the standard names from the existing Latin repertoire, digit,
letter and accent families and individual identifiers. It builds Expert
order from SID ranges and reused Latin identifiers. ExpertSubset preserves
that order while omitting groups of glyphs. ExpertEncoding places the full
Expert order in the defined byte positions. No third-party implementation,
font or mapping asset is included.

A development check compared all 391 generated standard identifiers, the
165 Expert and 86 ExpertSubset positions following .notdef, and the 256
ExpertEncoding slots to those assignments. The JVM tests exercise the
maximum prefix length for each predefined charset and reject an extra
glyph. CID-keyed fonts still require an explicit CID charset.

The fonttree expert probes use a project-authored pair of CFF1 faces.
To build the fixture, write the names Tri and Alt, two Top DICTs with
charset operands 1 and 2, both with encoding 1, empty string and global
subroutine indexes and a shared Private DICT with widths 300 and 100.
The three charstrings are two empty endchar descriptions and the original
triangle from FontSetInitTest with width delta 400. Glyph index two is
exclamsmall for Tri and dollaroldstyle for Alt. At size 10, switching
faces on byte 33 yields advances 5, 3 and 5. Name selection, charpath and
sampled pixels check that the outline follows the selected face.

Ghostscript 10.05.1 agreed on all six new Expert predicates.

## Outstanding format and device checks

* **Level 3 base formats and font types.** CFF and Type 42 have positive
  and malformed tests. The PLRM describes the Chameleon format as
  undocumented. [Type 14](chameleon.md) is available in Level 3 jobs
  with a host reader. Adobe binary compatibility remains unverified.

## Independent comparison

Ghostscript 10.05.1, run externally with conformance/compare.py settings,
matched 44 of 59 new Level 3 predicates. The other cases are the two
malformed sfnt requests, missing builder width, writing mode, a malformed
Type 1 glyph, conflicting IDs, three host .notdef cases, invalid child
selection, repeated root escape, missing CID descendant and three invalid
or incomplete font sets. These observations distinguish host policy,
unsupported formats and error handling. They do not establish which
implementation is correct for every case.

## Legacy Type 2 accents

Adobe Technical Note 5177, Appendix C describes the old four-operand
endchar form with an optional preceding width. The accent.* probes load
an original four-glyph CFF1 font set. Codes 70 and 71 encode A and acute,
while 65 selects Aacute. The charstring selects components by StandardEncoding
codes 65 and 194. A displacement of (-10,100) places a 20-unit accent above
a 100-unit base. Bounds are (-10,0) to (100,120). Widths are 500 with
an explicit delta and zero with this font's default. Obsolete dotsection
markers leave the unhinted path unchanged.

Ghostscript 10.05.1 agrees on all five valid programs. At StartData the
project validates every glyph and rejects missing, nested, undefined and
fractional component references with invalidfont. Those four error probes
differ from the comparator. This evidence concerns name-keyed FontSetInit
data. It does not extend the format claims for CID, CFF2 or Type 14.
