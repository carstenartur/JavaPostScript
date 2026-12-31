# Text measurement and positioning

This review uses the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.14.5, 5.1.4 and 8.2. The tests use independently written Type 3
glyphs with explicit horizontal and vertical advances. No platform font
files are needed.

## Levels 1–3

- `stringwidth` returns the displacement of the current point as two
  reals in an explicit profile. Measuring a string needs no current point.
  The tests check an empty string, a changed CTM, the relationship to
  `show`, preservation of the current point and suppressed glyph marks.
- `show` uses each glyph's ordinary advance. `ashow` adds a fixed vector
  after each glyph. `widthshow` adds a vector only for the selected code.
  `awidthshow` combines these two adjustments. The tests check matching
  and nonmatching codes, the final glyph, out-of-range codes, operand
  types, stack underflow and string access.
- An empty string still requires a current point for painting. Before a
  font is selected, explicit profiles use the font returned by currentfont.

## Levels 2–3

`xshow`, `yshow` and `xyshow` replace the ordinary advance with one or
two displacements per decoded character. The omitted component is zero.
The shared fixtures exercise readable arrays, procedures, packed arrays,
both byte orders, fractional and negative fixed point numbers, unused
numeric entries, malformed sequences, insufficient offsets and access
errors. Pixel samples check the position of two successive glyphs.

[TextPositioningTest](../src/test/java/io/github/carstenartur/postscript/TextPositioningTest.java)
also checks IEEE encodings, error recovery and a builder that changes the
source array. This implementation snapshots the displacement values before
painting. The composite tests in the existing JVM suite exercise multibyte
codes. This review covers the supported font decoders. Additional font
formats, complete composite font mapping, cache behavior, `charpath`,
`kshow`, `cshow` and `glyphshow` have their own scope.
