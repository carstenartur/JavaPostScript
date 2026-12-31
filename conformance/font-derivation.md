# Font derivation and selection

Based on the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§5.9, 5.10 and 8.2, especially the entries for makefont, scalefont and selectfont.

In explicit profiles the dictionary must be registered. A derived font is
read-only and lives in the VM of its source. Its matrix applies the original
font transform before the requested transform. OrigFont tracks the original
dictionary and ScaleMatrix accumulates successive transforms. Subsidiary
objects such as Encoding are shared. Nested Type 0 dictionaries are copied
with updated matrices. Mapping uses the original descendants to avoid
applying the accumulated transform twice. Dictionary reuse is not guaranteed.

The shared Type 3 cases exercise signs, fractions, rotation, operand access,
short matrices, malformed entries, VM allocation, current point preservation
and glyph placement. [FontDerivationTest](../src/test/java/io/github/carstenartur/postscript/FontDerivationTest.java)
also checks nested composites, noncommuting matrices and failed selection.

In Levels 2 and 3 selectfont uses registered resources directly. A miss
executes the current definition of findfont. The remaining operations are
internal. Ghostscript 10.05.1 calls the redefined findfont even on the
registered key in derive.selectfont.resident. The predicate retains the
direct lookup specified by §8.2. The review covers supported font formats
and mappings. Complete font loading and cache behavior remain separate.
