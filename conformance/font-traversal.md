# Composite and CID font traversal

These checks use PLRM third edition §§5.10 and 5.11, §8.2, and the CFF1
and Type 2 structures in Adobe Technical Notes 5176 and 5177. The
fonttree programs are original. No external fonts, outlines or mapping
tables are needed.

## Composite fonts at Levels 2 and 3

* Fixed 8/8, 1/7, 9/7 and SubsVector mappings select three characters.
  An anisotropic matrix sends the combined advance to (12, -21).
  cshow receives character codes 65, 66 and 67. Truncation checks cover
  the two-byte variants.
* The escape sequence selects horizontal and vertical builders. The two
  vertical glyphs are seven units apart and both use the displaced
  vertical origin. A trailing escape signals rangecheck. The next string
  starts again in descendant zero, including after a handled error.
  Separate show calls and xyshow exercise the same reset and positioning
  rules. The shift control bytes must differ.
* See [font interactions](font-interactions.md) for additional double
  escape, nested escape, selector overflow and illegal hierarchy checks.
  The host interprets a repeated escape at the root of mapping 3 as
  the literal escape in descendant zero. A test uses 253 as both the
  escape and the advance, so dropping or replacing the byte fails.
  The previously recorded Ghostscript disagreement on this edge remains.

## CMap and CID integration at Level 3

* A modal or fixed parent can select a CMap descendant. The CMap reads
  the residual byte and at most three more bytes. A trailing FF inside
  a two-byte code is data. The next FF at a character boundary can switch
  the outer font. Tests check matrix composition, root writing mode and
  positioned text. [CompositeTraversalTest](../src/test/java/io/github/carstenartur/postscript/CompositeTraversalTest.java)
  alternates fixed and CMap parents and verifies the shared 16-level bound.
  CMap replacements consume exactly the supplied bytes. Stateful
  replacements as CMap destinations are outside the supported profile.
* A transformed Type 4 bitmap initially advances by 10. Eviction exposes
  CID 0 with advance 6. Another test removes and reinstalls a bitmap while
  a notdef mapping selects an independent CFF descriptor in between.
  The observed advances are 5, 0.5 and 9. Invalid descendant indices,
  inappropriate fallback font types and reversed byte bounds are checked
  separately. See [CMap and CID](cmap-cid.md) for rearrangement, base
  mappings, incremental Type 0 programs and procedural forwarding.
* The compact CID fixture is a single CFF1 font named CIDLab with registry
  Lab, ordering Plot, supplement 0 and CIDCount 8. Glyph indices 0 and 1
  correspond to CIDs 0 and 7. Two private dictionaries give default widths
  300 and 500. The first charstring ends immediately. The second draws a
  triangle with legs 400 units long. At size 10 the widths are 3 and 5.
  Tests exercise charset formats 0, 1 and 2, FDSelect 0 and 3, direct
  glyphshow, local horizontal and vertical CMaps, substitution, transformations, pixels, charpath,
  resource metadata and VM restore. Bad selectors, a bad range sentinel,
  duplicate or excessive CIDs, invalid registry indices and a broken
  charstring fail before either resource is published.

This is a review of the bounded in-memory host implementation. Raw CID
CFF1 uses custom registry and ordering strings, horizontal widths and
identity font dictionary matrices. With no second set of metrics the ordinary width is used in both writing modes (PLRM §5.4).
Device-specific font installation, arbitrary filesystem resources, and
undocumented Type 14 descriptions remain outside this evidence.

## CFF resource and cache bounds

A font set can contain 16 faces with up to 65,535 glyphs in total and
256 font dictionaries per CID face. Dictionaries that refer to the same
local subroutine INDEX share its decoded offsets. The total entry count
of distinct local subroutine tables is bounded by the payload byte length
and one million entries. This prevents overlapping tables from multiplying
offset storage. [FontSetInitTest](../src/test/java/io/github/carstenartur/postscript/FontSetInitTest.java)
uses two faces referring to 256 subroutines, then shifts one pointer to
create an overlapping table which exceeds that bound.

The job caches Type 2 results by the immutable face, glyph index and
whether the caller needs outlines. The font matrix and any metrics
overrides are applied separately. The shared cache tests compare CID 7,
CID 0 and a fallback to CID 0 with admission enabled and disabled.
The JVM tests also cover face changes, alias selectors, repeated shows
and a derived scale. The existing job limits on face count, entry count
and logical storage apply to compact font sets as well.
