# User objects and binary object sequences

Original `objseq.` predicates exercise PLRM third edition §§3.7.6, 3.14
and 8.2 in both explicit profiles supporting these operators.

- The table lives in userdict, even when shadowed. Creation and growth
  use local VM and respect restore. Missing tables, unassigned cells,
  bounds, access checks and execution of literal and executable values
  have separate tests.
- Input byte order follows the token. Output follows setobjectformat.
  Format zero disables binary sequences. The four active formats are
  tested with explicit byte and tag checks on a string-backed filter.
- On input, an array may refer to top-level or subsidiary records, including
  itself (PLRM §3.14.2, pp. 166–167). Offsets count bytes from the first
  top-level record. Nonempty arrays require eight-byte alignment and must
  end before any string data. A zero length makes the offset irrelevant.
  [BinaryTopLevelArrayTest](../src/test/java/io/github/carstenartur/postscript/BinaryTopLevelArrayTest.java)
  checks writes through overlapping arrays and the procedure returned by
  `token`, malformed ranges, cycles and the reader's nesting limit.
- Structured output in Levels 2 and 3 uses text names and rejects
  packed arrays and operators. Cycles or nesting beyond 128 array levels
  raise limitcheck. Repeated references to an acyclic subarray are legal.
  Compatibility mode retains its indexed names and graph extensions.
- The external comparison differs for `writeobject.packed`,
  `writeobject.operator`, `writeobject.cycle` and `writeobject.shared`.
  The last uses a 36-byte buffer sized for a shared subarray. A writer
  duplicating the subarray can exhaust it. The probe tests this project's
  sharing guarantee, not a universal byte layout.

The [file probes](file-operators.md) check printobject with a private stdout buffer.
The JVM also checks the exact binary output bytes.
The defineusername extension remains limited to compatibility mode.
