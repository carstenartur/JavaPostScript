# Control flow and execution

These nine bindings apply in all three language levels. This review uses
the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.5, 3.6.5, 3.11 and 8.2, including the entries for `exec`, `exit`,
`stop` and `stopped` on printed pages 582, 585–586 and 697–698.

## Dispatch and recovery

- `exec` dispatches the supplied object according to its executable
  attribute. The programs distinguish a literal from its executable
  counterpart, check name lookup at execution time and cover operators,
  procedures, executable null, strings, files and packed procedures.
  Execute-only sources can run. Inaccessible source operands give
  invalidaccess, including when supplied directly to `stopped`.
- `stopped` executes its operand and appends false on completion. Its
  nearest active instance handles `stop`, appending true without undoing
  stack, dictionary or graphics effects. A direct stop leaves the previous
  error record alone. An error handler may itself use a nested `stopped`.
  Malformed input in an executable string or file preserves the results
  of completed tokens. The scanner reports a diagnostic string without
  copying potentially protected source bytes into the error record.
- `exit` resumes immediately after the innermost active iteration, even
  when invoked via another procedure. The programs cover `loop`, `for`,
  `repeat`, `forall`, `pathforall` and `resourceforall`. JVM tests add
  `filenameforall`, `cshow` and `kshow` with host file and font services.
  Crossing `run` or `stopped` gives invalidexit. An executable file
  passed to `exec` has no such boundary. Leaving an inner context
  restores the outer loop as an eligible destination.

[ControlTransferTest](../src/test/java/io/github/carstenartur/postscript/ControlTransferTest.java)
and [LoopExitScopeTest](../src/test/java/io/github/carstenartur/postscript/LoopExitScopeTest.java)
exercise job termination and dynamic scope. With an explicit profile
and no destination or intervening boundary, a bare stop or exit ends the
current job. A diagnostic is written when the host enables virtual stdout.
The compatibility profile retains its invalidexit exception. Host resource
limits still terminate execution. A quit inside stopped ends the job.
The standalone quit binding and general error machinery have separate scope.

The shared `invoke.` and `exit.` cases exercise both stack outcomes and
error records. The external Level 3 comparison agreed on all 89 predicates.

## Conditional execution and iteration

The five operators are specified in PLRM §§3.3.2, 3.5, 3.6.5 and 8.2
(printed pages 596, 606–607, 623, 645 and 693). All apply in Levels 1–3.

- `if` and `ifelse` consume the Boolean and procedure operands before
  executing the selected body. Both branches of `ifelse` must be valid
  procedures. A literal array raises typecheck. An execute-only procedure
  is usable, while a no-access procedure raises invalidaccess even when
  the condition would skip it. The same access check applies to loop
  bodies with no iterations.
- `repeat` consumes a nonnegative integer count. A negative integer raises
  rangecheck and a real, even a whole-valued one, raises typecheck. Tests
  include zero repetitions, nested repetitions and early termination with
  the largest supported positive integer count.
- `loop` calls its procedure until control transfers out. The programs
  cover dynamic procedure lookup, nested loops, exit and stop.
- `for` compares the counter to the bound before calling the procedure
  and includes an attained endpoint. The initial value or increment may
  require a real counter. A real limit alone leaves integer counters
  intact. Fractional tests use exact binary fractions. General real
  increments can accumulate rounding error. An increment of zero uses
  the ascending comparison and leaves the counter unchanged.
  An advance beyond the finite numeric range has already passed the
  finite bound. No out-of-range value is delivered to the body.
- Excess counter operands can fill the job-selected operand stack.
  The overflow array then captures the current operands, including prior
  iterations. [BranchAndLoopSemanticsTest](../src/test/java/io/github/carstenartur/postscript/BranchAndLoopSemanticsTest.java)
  checks this with both standard and custom handlers. It also checks
  integer and real endpoints, restored operands on invalidaccess and
  enforcement of the host execution budget for zero or ineffective
  increments, unbounded loops and very large counts.

The 80 original `flow.` language predicates add 75 combinations in Level 1
and 80 each in Levels 2 and 3. These include one packed-procedure case for
each operator in Levels 2 and 3. Each operator has a missing-operand case.
All shared error cases check the error name and offending command. The
separate Ghostscript 10.05.1 comparison agreed on all 80 Level 3 predicates.
