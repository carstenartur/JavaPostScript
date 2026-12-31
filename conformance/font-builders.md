# Font program review at LanguageLevels 1, 2 and 3

The scope is PLRM third edition §5.7, Tables 5.4 and 5.6, and §8.2
(charpath, setcachedevice and setcharwidth). The fontbuild tests contain
original synthetic Type 1 charstrings and Type 3 builders. They run in
the shared program and graphics suites without external fonts.

## Type 1 descriptions

* A local subroutine supplies both the advance and the triangle contour.
  Replacing it increases the advance from 5 to 7 and the side from 4 to 6.
  Restore brings back the original values. Samples inside and beyond the
  old triangle test the affected pixels at all levels. At Levels 2 and 3
  [FontIntegrationTest](../src/test/java/io/github/carstenartur/postscript/FontIntegrationTest.java)
  also compares contour heights in both input modes.
* The stroked square uses PaintType 2. A positive width is applied before
  the FontMatrix scales x and y independently. Two glyphs still advance
  by 20. The center stays blank after show and expanded charpath filling.
  Filling the raw contour covers the center. A missing StrokeWidth uses
  zero, a boolean width and unsupported mode are rejected.
* See [Type 1 program input](font-programs.md) for executable streams and
  [text positioning](text-positioning.md) for metrics and placement.

## Type 3 builders

* The inner font advances by 4 and paints a square. Two parent glyphs
  advance by 14 and place squares seven units apart. The selected font
  and enclosing width survive the child call, including an error handled
  by stopped. The same test family exercises glyphshow at Levels 2 and 3.
  A child's setcharwidth cannot lift an enclosing cache device's color
  restrictions.
* The eviction test observes one cached stencil after two shows of the
  same glyph, zero after VM restore and one after rebuilding. Samples
  check both copies of the mask and the gap in each row. The second row
  starts at (1, 7) and ends at (11, 7). Other cases disable admission,
  rotate the mask and exhaust the 200 transform slots. See
  [cache devices](glyph-cache.md) and [cache limits](font-parameters.md).

The host bounds simultaneous builders at eight and portable stroke
expansion at 4,096 segments. Stroke curves are flattened and a zero-width
stroke uses the portable hairline approximation in glyph space. This
review does not establish device-specific hinting, exact hairline pixels,
arbitrary encrypted font packaging or a particular cache replacement policy.
