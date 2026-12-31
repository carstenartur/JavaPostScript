# Arithmetic and graphics parameters

This project review covers 19 arithmetic operators and 12 graphics
parameter operators. The [matrix decisions](reviews.tsv) list test IDs
for each applicable level. The reference is the [Adobe PostScript Language
Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.3.3, 3.6.2, 4.2, 4.5.1 and 8.2, and Appendix B, Table B.1.

## Arithmetic in Levels 1, 2 and 3

The interpreter uses signed 32-bit integers and double-precision real
arithmetic. Each operator has a positive case, a wrong-type case and a
missing-operand case. The latter cases check the offending command.

| Operators | Behavior and boundaries |
| --- | --- |
| `add`, `sub`, `mul` | Two integer operands produce an integer when representable. Overflow or either real operand produces a real. An unrepresentable result signals undefinedresult. |
| `div`, `idiv`, `mod` | Ordinary division returns a real. Integer division truncates toward zero. The remainder has the dividend's sign. Integer-only forms reject whole-valued reals. Zero divisors and an unrepresentable integer quotient signal undefinedresult. The smallest integer modulo −1 gives zero. |
| `abs`, `neg` | Preserve number type and promote the smallest integer to real. |
| `floor`, `ceiling`, `round`, `truncate` | Preserve type, distinguish directions with both signs and resolve round ties toward the greater integer. Cases include the representable value just below 0.5 and large odd whole reals. |
| `sqrt`, `ln`, `log`, `exp` | Real results, including integral values. Invalid roots and logarithms signal rangecheck. Fractional powers of negative numbers, negative powers of zero and unrepresentable powers signal undefinedresult. |
| `sin`, `cos`, `atan` | Angles use degrees. The explicit profiles return exact zeros on the axes. Compatibility preserves the previous trigonometric approximations. The inverse tangent cases include the origin, axes and all four quadrants. |

The promotion tests compute the sign bit for 32- or 64-bit integers.
The rounding probe repeatedly halves the distance to 0.5 until the midpoint
rounds back to 0.5. [ArithmeticSemanticsTest](../src/test/java/io/github/carstenartur/postscript/ArithmeticSemanticsTest.java)
also checks exact local boundaries, overflow, tiny results rounded to zero,
signed zero and small offsets from the axes. Floating-point functions
are approximate within the implementation's precision. The restricted
calculator language and lexical conversion have separate requirements.

## Graphics state

- Levels 1–3 cover `setlinewidth`, `currentlinewidth`, `setlinecap`,
  `currentlinecap`, `setlinejoin`, `currentlinejoin`, `setmiterlimit`,
  `currentmiterlimit`, `currentflat` and `currentdash`. Levels 2 and 3 add
  `currentstrokeadjust`. Level 3 adds `currentsmoothness`.
- Line widths include zero and negative values. A negative width paints
  with its magnitude. Caps and joins accept integer codes 0 through 2.
  A real such as 2.0 signals typecheck. The miter limit starts at 10 and
  accepts numbers down to 1 inclusive. The tests cover missing operands,
  invalid values, preservation on error and gsave/grestore. Width, miter
  limit, dash offset, flatness and smoothness queries return real values.
- Flatness clips to 0.2–100 and smoothness to 0–1. Both settings and
  stroke adjustment survive initgraphics. Type 3 builders start with
  adjustment disabled and restore the caller's flag on exit.
- The dash query returns the selected array with its identity, access
  attributes and executable or packed form. Drawings retain a numeric
  snapshot. Empty patterns are solid. Pixel checks cover dash phase,
  negative width and projecting caps.
- [GraphicsParameterSemanticsTest](../src/test/java/io/github/carstenartur/postscript/GraphicsParameterSemanticsTest.java)
  exercises VM restore, inaccessible arrays, job-selected stack
  overflow on each getter, and numeric output types. The [graphics state review](graphics-state.md)
  covers dash limits, mutation and device colors. Global graphics state
  allocation, curve approximation, automatic stroke adjustment
  and shading tolerances remain open. The query reviews cover state
  retrieval independently of device-specific rasterization.

## Results

The 76 arithmetic predicates, 44 graphics parameter predicates and two
pixel programs passed in their applicable profiles on the JVM and in
Chromium with both JavaScript and Wasm GC. They add 350 program and
profile combinations per engine. The JVM used compiled and streaming
execution for the language predicates.

Ghostscript 10.05.1 ran as an external Level 3 process. All 76 arithmetic
predicates and 43 of 44 graphics parameter predicates agreed. For
`gparam.currentsmoothness.keep` the reference process changed smoothness
from 0.5 to 0.02. The expected retained value follows the list of changes
for `initgraphics` on printed page 612. A separate probe found that
Ghostscript accepted an inaccessible dash array. This interpreter requires
readable input. All fixtures are original MIT programs.
