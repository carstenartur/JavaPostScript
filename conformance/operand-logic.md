# Operand stack, constants, logic and ordering

This project review covers the 23 registry entries below in each of
LanguageLevels 1, 2 and 3. The [matrix decisions](reviews.tsv) identify
the individual shared programs. The reference is the [Adobe PostScript
Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.3–3.6 and the corresponding §8.2 entries.

## Stack effects and errors

- `pop`, `exch` and `dup` operate on whole object slots. The tests cover
  underflow, aliasing a writable string, duplicating an inaccessible array
  and exchanging different types. `clear` removes every operand including
  marks. `count` counts previous operands, including an empty stack.
- `index` copies the selected reference, counting from zero after consuming
  its argument. `roll` rotates the requested suffix. Both require integers.
  Cases cover both directions, zero and single-element spans, integral and
  fractional reals, and signed integer extremes. Negative counts signal
  rangecheck. A missing span signals stackunderflow before charging for it.
- `mark` and `[` push identical mark values. `counttomark` preserves
  the nearest mark, while `cleartomark` removes it and the items above it.
  Nested and empty segments test the boundary. An absent mark signals
  unmatchedmark.
- `true`, `false` and `null` are literal system bindings. Each is tested
  for value, type, access via systemdict and local shadowing.
- [OperandConformanceTest](../src/test/java/io/github/carstenartur/postscript/OperandConformanceTest.java)
  checks restored operands and error snapshots, stack growth at a job
  limit of eight elements in Levels 2 and 3, and a 97-element permutation
  for extreme shifts in all profiles. Host ceilings stay in force.

## Logic and ordering

- `and`, `or`, `xor` and `not` apply the full Boolean truth tables or
  operate on signed 32-bit patterns. Mixed types and integral-valued reals
  are rejected. `bitshift` shifts in both directions with zero fill.
  Counts at or beyond the word width discard every bit, including the
  most negative count. Missing operands take precedence over type checks.
- `lt`, `le`, `gt` and `ge` compare numerical values or two readable
  strings. Tests cover equal mathematical values across types, signed
  zero, unsigned bytes, shared intervals, empty strings, prefixes and
  high bits. Names, mixed types, short stacks and inaccessible strings
  exercise typecheck, stackunderflow and invalidaccess.
- [LogicAndOrderingTest](../src/test/java/io/github/carstenartur/postscript/LogicAndOrderingTest.java)
  checks truth tables directly in Java, shift results via unsigned
  multiplication and division, all adjacent byte values, operand recovery
  and the execution budget for long equal prefixes.

## Results and scope

The 92 new predicates passed at all three levels on compiled and streaming
JVM paths and in Chromium with the current JavaScript and Wasm GC builds.
Each program must leave exactly one true result. Ghostscript 10.05.1 ran
as a separate Level 3 process and agreed on 91. For `logic.bitshift.sign`
it returned −1 after shifting −1 right by one. The §8.2 entry for
`bitshift` (printed page 539) specifies zero fill. In this implementation
the result is 2,147,483,647. The predicate also shifts the result back
and checks that only the low bit was discarded.

The review concerns these bindings within the project's numeric and host
limits. Composite `copy`, closing delimiters, equality and general error
handling have separate requirements. The tests are original MIT fixtures.
