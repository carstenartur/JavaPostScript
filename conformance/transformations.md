# Coordinate systems and matrices

This review covers all 16 coordinate system and matrix operators in
Levels 1, 2 and 3. The reference is Adobe's [PostScript Language
Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.3, 3.7.2, 4.3 and 8.2. The [matrix decisions](reviews.tsv) identify
the applicable shared programs for each binding and level.

## Array and graphics state behavior

- `matrix` creates an independent writable identity matrix in the
  selected VM. `identmatrix` writes into an existing target. Numeric
  outputs in explicit profiles are reals, including whole values.
- `currentmatrix` and `defaultmatrix` return snapshots. `setmatrix`
  reads all six numbers before replacing the current transformation
  matrix (CTM). Subsequent edits of the array leave the CTM intact.
  `initmatrix` restores the device default while keeping the path and
  line width. Tests include saved graphics state and a raster device
  with a translated origin, inverted vertical axis and two pixels per
  point. The raster implementation retains its existing device precision
  adjustment for translations near a half-pixel boundary.
- `translate`, `scale` and `rotate` either modify the CTM or write into
  an explicit result array and leave the CTM unchanged. The programs
  include negative and zero factors, complete turns, signed angles,
  quadrant rotations and a non-axis angle. Explicit profiles reduce
  angles modulo 360 degrees and use exact zeros at quadrant boundaries.
  Compatibility retains the earlier rotation approximations and plain
  numeric representation for matrix and coordinate results.
- `concat` applies the operand transformation before the CTM.
  `concatmatrix` applies the first argument before the second. Tests
  distinguish reversed order, validate products with overlapping storage
  and check in-place inversion with `invertmatrix`.
- `transform`, `dtransform`, `itransform` and `idtransform` exercise
  both forms with unequal, nonzero off-diagonal components. Delta
  operators omit translation. Inverse tests allow small rounding errors.
  A singular CTM supports forward mapping. An inverse of a singular
  matrix signals undefinedresult.

## Errors and limits

A matrix requires exactly six cells. An incorrectly sized array signals
rangecheck. A non-array or a nonnumeric source component signals typecheck.
Readable procedures act as data. Packed inputs work in Levels 2 and 3.
A packed destination signals typecheck. An ordinary array without the
required read or write permission signals invalidaccess. Tests exercise
missing operands, access through aliases, executable output arrays and
VM restore. Each shared negative case checks the offending command.
The shared tests isolate individual errors. On separate probes with a
wrong last operand (`1 false translate`, `1 false scale`, `false rotate`),
Ghostscript 10.05.1 reported stackunderflow. This interpreter reports
typecheck for the nonnumeric operand in the form without a matrix.

[TransformationSemanticsTest](../src/test/java/io/github/carstenartur/postscript/TransformationSemanticsTest.java)
also exercises the configured operand limit, cached procedure execution
after mutation and restore, and overflow of a double-precision product.
Matrix results are validated before the first destination write. As with
other arithmetic, extreme inputs can exceed the range or precision of
intermediate calculations. Device selection, path construction and
rasterization accuracy have separate requirements.

## Validation

The 190 language programs and two pixel checks add 175 combinations for
Level 1 and 192 each for Levels 2 and 3. The language programs run in
streaming and compiled modes on the JVM. The same fixtures run in
Chromium with both JavaScript and Wasm GC. All 559 combinations passed
on each target. The two drawings distinguish orientation and translation
using interior samples. Ghostscript 10.05.1 agreed on all 190 language
programs in a separate Level 3 process. The comparison uses the predicates
in [programs.tsv](../src/browser/test/programs.tsv), including the explicit
tolerances for approximate arithmetic. All fixtures are original MIT tests.
