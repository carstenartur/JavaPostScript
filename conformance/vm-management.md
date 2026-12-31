# Virtual memory and save boundaries

The original `memory.` predicates cover the operator contracts in PLRM
third edition §§3.7 and 8.2 and the user parameters in Appendix C.
The same programs run on the JVM and both browser backends.

- Save records the graphics boundary, local allocation epoch, undo checkpoint,
  font selection and user limits. Nested restore can skip an inner boundary.
  Strings retain byte writes. Array and dictionary updates revert.
- Restore checks live operand and dictionary roots, pending procedure cells
  and active stream stages before rollback. A final executable cell no longer
  holds its procedure live. A newer save on the stack prevents restoration.
  A second reference to the target becomes unusable after restoration.
  The retry case checks that a failed validation leaves the save usable.
- This host preserves global changes across restore. The shared aliases use
  the same allocation mode. The reported maximum is constrained by both the
  selected space's ceiling and the remaining common budget.
- VMThreshold accepts the default sentinel through both parameter interfaces.
  VMReclaim controls automatic reference trimming and immediate cache release.
  Logical charges are conservative. The host cannot measure all unreachable
  objects or force JVM or browser garbage collection. Cache release cannot
  refund arbitrary charges or bypass the configured limit.

The tests do not establish full garbage collection semantics, job encapsulation,
Level 1 name reclamation or lifetime checking for all executable source forms.
