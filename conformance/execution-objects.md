# Execution stack, binding and object comparisons

The original `execution.` probes exercise PLRM third edition §§3.12 and
8.2 in each applicable profile.

- The host exposes active procedures, executable strings and executable
  files, oldest first, including the caller of execstack. Both stack operators use this same model through
  nested execution and stop. Internal continuations and outer scanner
  frames are omitted. Snapshots preserve access rights and return a
  shared prefix of the supplied array, including executable arrays.
- Bind resolves executable names only when the current definition is
  an operator. It follows nested executable arrays, skips read-only
  ordinary procedures and can bind packed cells. A nested reference
  becomes read-only while separate aliases keep their access rights.
  Optional idiom substitution is outside this review.
- Equality compares array intervals by storage and range, files by stream,
  and readable strings and names by contents. Executability does not
  distinguish equal names. Long byte comparisons consume execution steps.

In `execution.bind.undo` both hosts restore the original name. Ghostscript
10.05.1 retains a read-only reference. This host undoes both local cell
writes, including replacement of the nested procedure reference.
