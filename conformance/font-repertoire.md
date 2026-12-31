# Appendix E and the host font repertoire

PLRM third edition, Appendix E introduction and Table E.1, describe
common font collections. The language does not mandate a particular
collection of installed fonts. The required built-in vectors are
StandardEncoding at all levels and ISOLatin1Encoding from Level 2.
CE, Expert and Symbol are examples of font-specific encodings. See
[encoding vectors](encoding-vectors.md) for array identity, access,
shape and individual codes.

The repertoire programs look up all 33 Latin face names exposed by
the host and check every selector of each available built-in vector
against the corresponding CharStrings dictionary. The Symbol probe
checks case, assembly pieces, an integral extender and an undefined
slot. These programs require no system fonts.

[EncodingVectorsTest](../src/test/java/io/github/carstenartur/postscript/EncodingVectorsTest.java)
goes beyond the dictionary checks on Java2D. For the 222 distinct defined
names across both vectors and seven additional named characters, each
resolved Latin face must support the character. Each visible character
must also produce a nonempty path. Space must advance. This tests 7,557
face and name pairs. Checking canDisplay separately catches missing-glyph
boxes that would pass a path-only test.

The local Standard Symbols PS face initially failed this check for 26
visible names. These were the six legal marks in two styles and 20
extensible pieces. The Java2D provider selects the face's private-use
positions if present. See the [Adobe Symbol mapping published by
Unicode](https://www.unicode.org/Public/MAPPINGS/VENDORS/ADOBE/symbol.txt).
This affects outline selection and measurement. Text extraction retains
the original Unicode mapping. With that face available, the test checked
all 189 defined Symbol selectors including space. This part runs when
the resolved face has the private-use parenthesis component.

The tests cover the host's built-in encoding contract. They do not
establish identical type designs, widths or physical font availability
across systems. Logical substitutes may be used. The optional extended
Latin and Expert collections and a native ZapfDingbats encoding are
outside these two built-in vectors. No fonts, metrics files or outline
data are bundled by this change.
