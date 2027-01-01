# Job execution, binding and resource limits

The review follows the PostScript Language Reference, third edition,
§§3.1–3.5, 3.7–3.14 and 8.2, and Appendices A, B, C and F. The shared
`audit.` and `fileops.audit.` programs are original MIT tests. See
[reviews.tsv](reviews.tsv) for the applicable levels and exact cases.
These are bounded interpreter and virtual device results.

## Input and object identity

- The scanner distinguishes incomplete exponents from numbers, checks
  signed radix boundaries, and preserves escaped bytes, NUL separators
  and literal names. BinaryNameAndJobTest also splits an escaped CRLF
  at an input buffer boundary and checks absolute source offsets.
- Interval aliases share data and preserve access restrictions. Packed
  arrays, executable views and live writes are exercised separately.
  Level 1 checks a full dictionary and the original dictionary copy
  rules. At Levels 2 and 3 dictionaries can grow.
- The system name table has 451 entries in the ranges 0–225 and 256–480.
  Tests verify both directions, holes, positive indices outside the table
  and case sensitivity. IndexedNamesIT compares all entries in each of
  the four object formats against a separate Ghostscript process.
  An unassigned index reports undefined with the corresponding system
  name as command, including within a scanned procedure. Tests also
  exercise disabled binary parsing, malformed offsets, truncated data and
  shared object identity within a sequence.

## Execution and errors

- ExecutionStack holds active procedures, executable strings and executable
  files in call order. Both stack queries and the snapshots in $error use
  that order. The outer host and private loop continuations are omitted.
  Tests trace dynamic lookup, early exit, stopped execution, resumption
  and unwinding. A procedure's last instruction can still be inspected,
  but has no following operand to fetch from a discarded VM allocation.
  Pending procedures and inputs are checked before restore.
- ErrorHandling owns errordict, $error and the error detail for the active
  operator. Replacement handlers can delegate to the previous procedure.
  Probes cover nested errors, local stack snapshots, optional recording,
  reporting and clearing, parameter failures, and restoring an earlier
  handler. Binary literals and text use the same overflow path. The old
  operands are preserved in an array when a recoverable operand limit
  is exceeded. Dictionary overflow restores the permanent dictionaries.
- At a job-selected execution limit the failing object never enters the
  stack. A custom handler can use one emergency frame. A second overflow
  invokes default error handling. These operations cannot increase the
  hard execution or host recursion ceiling of 128. Configurable dictionary
  depth is capped at 128 and operand capacity at the job budget. The
  tests check the last permitted level and the first excess push.
- The implementation limits in Appendix B vary by host. A job with 1,024
  work units accepts a 1,024-entry dictionary capacity. An array or string
  consumes one unit per element in addition to the size literal and the
  allocation operator. A two-token job accepts 1,022 elements and rejects
  1,023 for lack of work. A requested size of 1,025 exceeds the size
  ceiling itself. Hard host limits abort execution. They cannot be raised
  from PostScript. Tests also exercise zero and negative sizes.

## Binding, resources and VM

- Ordinary bind resolves operator names, handles cycles and seals nested
  procedure references. The Level 3 IdiomRecognition parameter defaults
  to true. Only the completed candidate is compared with templates from
  visible IdiomSet resources. Operators in a template must already be
  bound. Pair comparison uses eq and up to ten levels of array contents.
  Matching consumes job work. The original candidate keeps its bound cells.
  Only the returned procedure changes.
- Tests cover local shadowing, global allocation, removal, restoration of
  both settings and resources, and a global candidate with a local
  replacement. The virtual machine has no external idiom repository.
  The Level 2 user parameter dictionary omits IdiomRecognition.
- The other registration tests cover typed and implicit categories,
  resource enumeration, non-name keys and lifecycle. Levels 2 and 3
  distinguish local and global dictionaries, shareddict, the visible
  global font directory aliases and user object storage. Level 3 reports
  the supported CID font types 9, 10 and 11. The default VM leaves [Type 14](chameleon.md) unavailable.
  The implementation advertises only the resources of this host.
- Nested save, restore and reallocation are checked on mutable objects,
  global references, bytes, aliases and pending executable inputs. User
  and device parameter changes are validated before commit. Unknown user
  settings are ignored, recognized settings are type checked, and current
  values are returned in fresh dictionaries.

## Files and filters

Each job starts with independent dictionaries and input positions.
Named files, mounted devices, enumeration, closing and nested run
operate on the host's virtual store only. An explicit quit ends that
job. No host files, server password mechanism or interactive terminal
are implied. See [job control](job-control.md).

The Level 3 encoder inventory is checked through resourcestatus.
ASCIIHex, ASCII85, RunLength, LZW and Group 4 fax tests include exact
bytes. Compression tests check width transitions, packed samples, output
chaining and zlib inflation. DCT tests inspect the encoded stream and
decoded samples. NullEncode separately checks output, close, flush,
source direction and invalid access. The optional encoder review is for
the advertised capabilities in [the guide](../docs/USER_GUIDE.md).

CompressionParameters applies one set of row rules on input and output.
Under explicit language levels an inactive predictor ignores Columns,
Colors and BitsPerComponent. With prediction enabled, the parameters
must be valid. Level 2 rejects PNG prediction and nondefault LZW packing.
The compatibility profile retains legacy parameter checking. The Level 3
reusable stream tests include truncated rows and invalid selector bytes.
The [filter review](filter-parameters.md) covers external DCT tables,
two-component baseline scans and malformed dictionaries.
