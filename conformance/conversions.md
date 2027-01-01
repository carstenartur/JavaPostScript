# Types, conversions and random numbers

This review links eleven operators to their [shared language tests](reviews.tsv)
in each of the three explicit profiles. The references for object attributes
and execution are the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.3, 3.5.5, 3.14.2 and 8.2, especially printed pages 566, 568,
705 and 721.

## Types and execution attributes

- `type` returns an executable name. Tests cover each type in the table
  on page 705 and dispatch through a user-defined handler for a type
  name. The Java result list exposes names as `Interpreter.Name`.
  PostScript sees the execution attribute before this conversion.
- The dictionary of a font has type dicttype. Its opaque FID has type
  fonttype. Tables 3.2 and 5.2 and the `definefont` entry (pages 569–570)
  distinguish a new font dictionary from another registration of the
  same font. Level 1 needs a free slot and rejects an existing FID.
  In Levels 2 and 3 a copy can carry the old FID into `definefont`, which
  assigns a new identifier. [FontIdTest](../src/test/java/io/github/carstenartur/postscript/FontIdTest.java)
  covers failed registrations and VM restore. Compatibility retains its
  previous font dictionaries. The complete font and CIDFont registration
  procedures have separate requirements.
- `cvx` and `cvlit` change the execution attribute of one reference.
  `xcheck` observes that attribute independently of read and write
  permission. The programs test both conversions, repeated conversion,
  restricted aliases, executable names, shared arrays and strings,
  packed arrays, saved VM and dictionary stack snapshots. Each of the
  four operators signals stackunderflow without its operand.
- Executing a literal operator puts it on the operand stack. Executing
  an executable null does nothing. Invoking a procedure through its
  name and changing a cell in a running procedure exercise both paths
  through the instruction cache. Ordinary data such as numbers and
  dictionaries keep their flags through storage and retrieval.
  [ExecutionAttributeTest](../src/test/java/io/github/carstenartur/postscript/ExecutionAttributeTest.java)
  also checks dictionary keys, stack recovery on error and the scalar
  attribute bit in the four binary sequence formats. Binary encoding
  of arbitrary objects and the behavior of individual consumers remain
  separate reviews.

Ghostscript 10.05.1 agreed on 65 of 66 Level 3 attribute predicates.
For `flag.change.packed-scalar` it returned a literal integer after
packing an executable integer. JavaPostScript keeps the original
attribute, following the object model in §§3.3.2 and 3.3.6 and the
operand order and storage rules of `packedarray` in §8.2.

## Numeric conversions and text output

The reference is the [Adobe PostScript Language Reference, third
edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.2, 3.11 (Table 3.16), 3.12.2, 3.14 and 8.2 (printed pages
566–568 and 701), and Appendix B. The four operators apply in all
three levels.

- `cvi` truncates toward zero before testing the signed 32-bit range.
  `cvr` produces a real even for an integer or a whole-valued result.
  Both read the first complete object from a readable string using the
  same scanner as `token`. Cases cover comments, exponents, radix
  literals, trailing data and nonnumeric objects. A malformed number
  such as `2#112` scans as a name and produces typecheck. An incomplete
  procedure, unclosed string or missing token produces syntaxerror.
  Levels 2 and 3 include immediate lookup and binary numeric tokens
  with the selected object format.
- `cvrs` takes an integer radix from 2 through 36. Decimal output uses
  the same representation as `cvs`, including a real token for a whole
  real. Other bases use the unsigned bits of the truncated integer.
  Cases include zero, negative values, fractional inputs, overflow,
  invalid bases and a whole-valued real in the radix position.
- `cvs` converts numbers, names, operators and booleans. It copies bytes
  from readable strings, including overlapping intervals. Other types
  produce `--nostringval--`, including null and inaccessible arrays.
  Both output operators return a view of the bytes written. Checks
  cover aliasing, length, executability, VM location, insufficient
  space and write protection. Each operator has a stack underflow test.

[NumericConversionSemanticsTest](../src/test/java/io/github/carstenartur/postscript/NumericConversionSemanticsTest.java)
checks every radix, fractions beyond both integer boundaries, operands
and buffer contents after errors, and execution limits while scanning.
[NumericLiteralTest](../src/test/java/io/github/carstenartur/postscript/NumericLiteralTest.java)
also covers recoverable limitcheck for oversized numeric tokens. Real
formatting is implementation dependent. The shared tests reparse it
to check the value and type.

When the operand already has the requested numeric type, the original
reference survives, including the executable bit (PLRM pp. 566–567).
The two attribute tests exercise positive integers, whole and fractional
reals and conversions across types. Previously the interpreter always
constructed a new literal number, losing the flag even on an identity
conversion. A conversion across types still returns a literal.

The 86 original `convert.` predicates cover 248 program and profile
combinations. A separate Ghostscript 10.05.1 Level 3 process agreed
on 83 of 86 predicates. For `convert.cvi.binary-short` and
`convert.cvr.binary-short`, both implementations report syntaxerror.
Ghostscript puts a diagnostic string in `$error /command`. This
interpreter records the active conversion operator per Table 3.16.
In `convert.cvrs.type` Ghostscript reports rangecheck for a string in
the numeric operand position. This interpreter reports typecheck
because §8.2 requires a number there.

## Random numbers and checkpoints

PLRM §§3.6.2 and 8.2 (printed pages 637, 652 and 692) define the result
range, reproducible seeding and per-context state. The particular sequence
is an implementation choice. JavaPostScript starts each job at 1 and uses
the Park–Miller generator. It maps all signed 32-bit seeds into the nonzero
state space. The state returned by `rrand` can therefore be passed directly
to `srand` to resume the sequence.

The eleven shared predicates check integer results in the inclusive range
0 through 2,147,483,647, repeated state queries, resumed output, signed
seed limits, zero, VM restore and the single operand consumed by `srand`.
Missing seeds raise stackunderflow. Boolean and real seeds, including
whole-valued reals, raise typecheck. The tests check the operand stack,
offending command and retained state on failure.
[RandomStateTest](../src/test/java/io/github/carstenartur/postscript/RandomStateTest.java)
also checks isolated jobs and a recoverable operand stack overflow on
`rand` and `rrand` in Levels 2 and 3. JavaPostScript checks for space before
advancing the generator so a failed push cannot consume a value.
Ghostscript 10.05.1 agreed on all eleven shared Level 3 predicates.

## Results

The 161 original MIT programs add 140 combinations in Level 1 and
161 in each of Levels 2 and 3. The JVM ran all 462 in compiled and
streaming modes. The same 462 combinations passed in Chromium on
both JavaScript and Wasm GC. Ghostscript ran in a separate process
as an external Level 3 comparison. It agreed on 157 of the 161
predicates. The four differences are documented above.
