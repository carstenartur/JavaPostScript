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
- Structured output in Levels 2 and 3 uses text names and rejects
  packed arrays and operators. Cycles or nesting beyond 128 array levels
  raise limitcheck. Repeated references to an acyclic subarray are legal.
  Compatibility mode retains its indexed names and graph extensions.
- The external comparison differs for `writeobject.packed`,
  `writeobject.operator`, `writeobject.cycle` and `writeobject.shared`.
  The last uses a 36-byte buffer sized for a shared subarray. A writer
  duplicating the subarray can exhaust it. The probe tests this project's
  sharing guarantee, not a universal byte layout.

The JVM checks printobject against a virtual stdout. It remains partial
in the matrix because the portable predicate harness has no stdout sink.
The defineusername extension remains limited to compatibility mode.
