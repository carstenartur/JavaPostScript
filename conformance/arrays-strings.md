# Arrays, packed procedures and byte strings

The review covers 14 operators across 39 profile requirements. The
[review table](reviews.tsv) links each decision to the exact programs.
The references are the [Adobe PostScript Language Reference, third
edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.2, 3.3, 3.6, 3.7.2 and 8.2 and Appendix B. The programs are original
MIT tests. The interpreter retains its configured execution and VM limits.

## Array construction and storage

- `array` creates an independent writable array initialized with nulls.
  Cases include zero, negative and non-integer sizes and missing operands.
  `]` consumes the nearest mark and gathers the evaluated operands in
  order. Missing marks, nested arrays, empty arrays and the current VM
  allocation mode are tested. Global arrays cannot retain local composites.
- `aload` pushes each element in order followed by the original reference.
  `astore` updates writable cells in reverse stack order and returns the
  same array. Tests cover empty arrays, procedures, access restrictions,
  mutations through aliases, missing operands and save/restore.
  For a global destination, every input is checked before any write.
- `length` counts elements, dictionary entries or bytes as appropriate.
  It handles literal and executable names, procedures, packed arrays,
  empty objects, wrong types, denied reads and stack underflow.
- `getinterval` preserves the storage, attributes and allocation mode of
  the source. An empty interval can start at the end. `putinterval`
  accepts packed sources and writable ordinary destinations for arrays.
  String transfers operate on bytes. Cases cover mixed types, whole-valued
  real indexes, negative bounds, very large integers, denied access,
  overlapping slices in both directions and incomplete operand lists.
- In Levels 2 and 3, `packedarray` yields a literal read-only array.
  The tests exercise element order, shared references, invalid counts
  and VM allocation. `setpacking` changes the scanning of new procedures,
  including nested procedures and those read by `token`. Existing
  procedures and literal array construction retain their behavior.
  `currentpacking` reports the mode before and after changes and VM restore.

[ArrayOperatorSemanticsTest](../src/test/java/io/github/carstenartur/postscript/ArrayOperatorSemanticsTest.java)
checks overlapping transfers across executable and literal views,
all positions of an illegal global reference, successful writes across
restore, job-selected stack overflow and a 65,535-element array.
The shared `seq.` tests also exercise `copy`, `get`, `put` and `forall`.
These have additional operand forms with separate review requirements.

Ghostscript 10.05.1 agreed on 135 of 136 new `seq.` predicates in a
separate Level 3 process. For `seq.astore.readonly` it accepted a
read-only procedure of length zero. This project checks write access
before the first store, including an empty destination. This is the
project's interpretation of §§3.3.2 and 8.2 (`astore`, `readonly`).
There is no explicit empty-array exception in those entries.

## Byte strings and names

The PLRM references are §§3.3, 3.7.2 and 8.2 (printed pages 529, 566,
655–656 and 699), with implementation limits discussed in Appendix B.

- `string` allocates a fresh, writable literal string in the current VM
  mode. Tests check zero initialization, empty strings, independence,
  the last byte in a 65,535-byte allocation, and changes to bytes in a
  surviving string across restore. Invalid length probes include a
  negative integer, a whole-valued real, a string and a missing operand.
- `search` returns the suffix, first matching interval, prefix and true.
  `anchorsearch` checks only offset zero and omits the prefix. Tests
  distinguish empty patterns from failed matches, overlapping prefixes,
  binary data, case differences and a longer pattern. Writing through
  the returned intervals changes the original target. The target supplies
  access, executability and VM location even when the pattern differs in
  those attributes. A miss returns the original target and false.
  Missing operands, incorrect types and inaccessible strings exercise the
  error paths.
- `cvn` preserves the literal or executable attribute and captures the
  byte sequence independently of later edits to the string. Tests cover
  an empty name, delimiters, high bytes, embedded zero, execution through
  a built-in name, invalid access, wrong type and stack underflow.

[StringOperatorSemanticsTest](../src/test/java/io/github/carstenartur/postscript/StringOperatorSemanticsTest.java)
checks every byte value in offset intervals, error recovery, overflow
at a job-selected stack limit and the execution budget. Search reads the
original intervals directly. Conversion to a name charges for the full
input. The review uses the existing host execution, source and logical
VM limits. The sizes in PLRM Table B.1 are typical values. A separate
Ghostscript 10.05.1 Level 3 process agreed on all 53 new string predicates.
