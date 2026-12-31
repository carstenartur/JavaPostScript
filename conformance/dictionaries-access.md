# Dictionary and access semantics

These 28 bindings account for 80 profile requirements. The [review
table](reviews.tsv) links the decisions to individual programs. Each
program checks an observable stack result, a side effect or a specific
error. The review applies within the project's configured host limits.

## Dictionary operations

The review follows the [Adobe PostScript Language Reference, third
edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.3.9, 3.4, 3.7 and 8.2, including the summary in §8.1. It covers 19 bindings
and 53 operator and profile combinations.

- `dict` creates a fresh dictionary in the selected VM. Level 1 fixes its
  capacity. Replacing an existing entry in a full dictionary is valid.
  Levels 2 and 3 allow growth. `maxlength` reflects reserved space, which
  survives `undef`. The interpreter accounts for two logical references
  per slot and restores local capacity on VM rollback. Negative sizes,
  real arguments and inaccessible dictionaries have separate error tests.
- In Levels 2 and 3, `<<` pushes a mark. `>>` consumes key and value pairs
  down to the nearest mark. The explicit profiles apply the repeated
  definitions from the top of the stack as described on printed page 525.
  For duplicate keys, the first pair in source order therefore wins.
  Compatibility mode retains its earlier last-pair behavior. Tests cover
  nesting, empty dictionaries, reserved space, missing marks, odd counts,
  null keys and local references in global dictionaries.
- `systemdict` and `userdict` refer to the permanent bottom and initial
  current dictionary, respectively. Levels 2 and 3 insert `globaldict`
  between them. The binding review checks position, identity and access.
  Individual contents and device extensions have separate requirements.
  `begin`, `end`, `countdictstack`, `currentdict` and `cleardictstack` are
  tested with repeated scopes, shadowing and underflow. Overflow preserves
  the old stack in a local array and reactivates the permanent scopes
  before dispatching the handler. `dictstack` returns the shared prefix
  of the supplied array, including executable arrays. It checks access,
  length and global storage constraints before writing.
- `def` updates the current scope. `store` updates the nearest existing
  binding or creates one in the current scope. `load` returns the value
  without executing it. `where` locates the owning scope and `known`
  tests a specific dictionary, including entries whose value is null.
  `undef` in Levels 2 and 3 also accepts an absent key.
  The tests cover cache invalidation, inaccessible keys and dictionaries,
  missing operands, read-only targets and local and global changes
  across save and restore.
- String keys are converted to names. Numeric equivalents share one
  binding, including signed zeros. Other key tests include executable
  names, booleans, marks, operators, dictionaries, cyclic arrays,
  array intervals and procedures. Composite keys use storage identity
  without traversing contents. The global store check applies to both
  keys and values. [DictionarySemanticsTest](../src/test/java/io/github/carstenartur/postscript/DictionarySemanticsTest.java)
  exercises rollback of an original key through a restricted alias,
  composite copying and enumeration, logical VM limits, stack overflow
  and atomic rejection of illegal global references.

The 106 original MIT programs in the `scope.` group passed on both JVM
execution paths in 279 applicable profile combinations. In a separate
Level 3 process, Ghostscript 10.05.1 agreed on 100 of 101 predicates.
For `scope.load.key`, Ghostscript returned `undefined` for an inaccessible
string. The project requires read access before converting that string
to a name and expects `invalidaccess` (§§3.3.2, 3.3.9 and 8.2, printed
page 622).

## Element access, copying and enumeration

PLRM §§3.3, 3.7.2 and 8.2 describe these four operators. The shared
`seq.` and `entries.` programs exercise the following cases across the
applicable profiles.

- `get` accepts integer indexes into arrays, packed arrays, procedures
  and byte strings. It returns an element without executing it or a byte
  as an integer. A missing dictionary key is undefined. Tests include
  empty and out-of-range accesses, shared values, executable names,
  inaccessible operands, wrong types and stack underflow.
- `put` checks integer byte values from 0 through 255. Tests cover
  overwrites, integer-only indexes, procedure re-execution after an edit,
  read-only arrays, dictionary growth, Level 1 capacity and invalid
  local references stored in global dictionaries.
- `copy` duplicates a suffix of the operand stack for an integer count.
  For composite values, the tests check shallow copies, overlapping
  arrays, executable views, string prefixes, packed sources, and the
  identity and access of graphics state destinations. Level 1 dictionary
  destinations must be empty and large enough and inherit read-only
  access from the source. Levels 2 and 3 allow growth and preserve the
  destination's access. A packed array is outside the destination types
  listed for `copy` on printed page 548.
- `forall` visits indexed elements in order and passes dictionary entries
  as key-value pairs. Cases cover empty sources, exit, execute-only
  bodies, inaccessible operands and changes to upcoming elements. A
  snapshot of the dictionary keys excludes additions during the loop.
  Removed entries are skipped. Numerically equal integer and real keys
  share an entry and enumeration retains the original type, including
  after a save, removal by an equivalent key and restore.

The 50 original MIT programs in `entries.` cover 130 program and
profile combinations. Ghostscript 10.05.1 agreed on 44 of 46 applicable
Level 3 predicates. It reported `undefined` for `entries.get.key` and
`entries.get.null`. JavaPostScript checks string readability before
name conversion and rejects null as a key under §3.3.9. The expected
errors are `invalidaccess` and `typecheck` respectively.

## Access attributes

The review covers `rcheck`, `wcheck`, `readonly`, `executeonly` and `noaccess`
in Levels 1–3. The references are the [Adobe PostScript Language Reference,
third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.3.2 and 3.8.2, and the §8.2 entries on printed pages 584–585, 628–629,
638, 640 and 718.

- The query tests distinguish readable, writable and executable references.
  Arrays, procedures, strings and files retain their original access when a
  second reference is restricted. Cases cover repeated reductions, attempted
  upgrades, wrong operand types, missing operands and the offending command.
  Level 2 and 3 cases include immutable packed arrays and streams in both
  directions. Output-only files cannot acquire read or execution access.
- A dictionary shares its access attribute across references.
  `noaccess` on a read-only dictionary signals `invalidaccess` and
  preserves its contents. A dictionary cannot take `executeonly`, including
  when it is already inaccessible. Local dictionary restrictions participate
  in VM save and restore.
- The built-in product and version strings use read-only storage. As an
  extension, graphics state objects accept read and write queries and can
  be restricted to read-only or no access. Each reference keeps its own
  attributes while sharing the stored graphics state.
  [AccessAttributeSemanticsTest](../src/test/java/io/github/carstenartur/postscript/AccessAttributeSemanticsTest.java)
  exercises identity, copying, updates, rollback, restore lifetime and file
  access using an in-memory file system.

All 58 original MIT programs in the `rights.` group passed on the compiled
and streaming JVM paths, covering 157 program and level combinations.
Ghostscript 10.05.1 agreed on all 58 in a separate Level 3 comparison.
The general literal/executable conversions, global graphics state allocation
and enforcement by individual consumers of restricted objects have separate
requirements.

## Cross-runtime checks

The JVM, JavaScript and Wasm GC passed all 566 additional program and
profile combinations. The browser builds ran in Chromium. The JVM tests
also exercise interactions between graphics state aliases and dictionary
keys. A restricted graphics state reference identifies the same stored
key as the original reference.
