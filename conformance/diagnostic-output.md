# Diagnostic output and prompt

Original `fileops.diagnostic.` cases exercise PLRM third edition §§2.4.4,
3.8.3 and 8.2. The shared programs check stack effects, errors, executable
procedure references and redefinition. The JVM suite also compares bytes
in the virtual output store.

- In explicit profiles `=`, `==` and `prompt` are built-in procedures.
  Bind leaves references to them available for later lookup. The
  literal.late probe redefines `==`. The external checker retrieves its
  own output procedure from systemdict so that the redefinition cannot
  mask a passing result. Ghostscript 10.05.1 passes this probe.
- Plain output uses cvs conventions and one trailing newline. Detailed
  output escapes binary strings and renders arrays, procedures, names
  and operators. Type labels replace opaque objects, unreadable contents,
  cycles and arrays beyond 32 nested containers. Shared children remain
  printable in separate branches.
- Stack and pstack visit a snapshot from top to bottom. Output requires
  host-authorized virtual stdout. No diagnostic operation grants access
  to a system terminal.
- Prompt writes and flushes PS> in explicit levels. Compatibility mode
  retains its stack count and primitive bindings. The virtual executive
  [prompts per statement](job-control.md) in explicit profiles and honors an overridden prompt. Echo
  applies to executive input only. Interactive line editing and terminal
  scheduling are outside this review.
