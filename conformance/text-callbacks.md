# Kerning and character mapping callbacks

The reference is the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§5.10.1 and 8.2, especially the entries for kshow and cshow. The shared
programs define original Type 3 glyphs with known advances.

## kshow (Levels 1–3)

The procedure runs between consecutive characters. It receives the previous
and following byte codes as integers after the first glyph of the pair has
advanced the current point. Its changes to position and line width persist.
The original font is restored before the next glyph. Tests include empty
and one-byte strings, unsigned codes, missing current points, operand and
access errors, and marks before and after a kerning adjustment. The
composite rejection test uses the Type 0 support in Levels 2 and 3.

## cshow (Levels 2–3)

The procedure receives the mapped code and two real width components.
Measurement needs no current point and paints no marks. The procedure can
move the point or paint. During composite mapping, currentfont identifies
the selected descendant with the accumulated transformation. The original
font is restored on return, exit and error.

[TextCallbackTest](../src/test/java/io/github/carstenartur/postscript/TextCallbackTest.java)
also exercises nested calls, rootfont and a synthetic bitmap CIDFont. For
a mapped CID the procedure sees the last input byte. A show operation using
that font must supply exactly this byte and paints the previously selected
glyph. Other strings cause rangecheck. These tests cover the supported
decoders. They do not establish completeness of CMap or CIDFont support.

For an inaccessible callback, JavaPostScript reports invalidaccess as for
other attempts to execute an inaccessible procedure (PLRM §3.5 and §8.2).
Ghostscript 10.05.1 reports typecheck for callback.cshow.procedure-access.
The shared predicate retains the project's access check.
