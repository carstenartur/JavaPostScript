# Reducing a failing PostScript file

When a job fails, isolate its uncaught interpreter error before preparing a
test case. From a source build, run the local JVM tool with the operator
and error reported by the debugger.

```sh
java -cp "target/classes:$(cat target/core.cp)" io.github.carstenartur.postscript.render.ReduceCli \
  job.ps reduced.ps --error undefinedresult --operator div --trials 96
```

Choose a new output path. The tool refuses to overwrite an existing file.
Both selectors are optional. Without them the original failure becomes the
target. With selectors, a mismatch stops the tool before it writes a file.
The output preserves the interpreter diagnostic, token kind and nested operator
context while allowing source offsets to move. A smaller file may still have a
different underlying cause. Check it before adding it to a test suite.

Each trial removes a group of lines or tokens and runs a fresh interpreter
with in-memory files. The tool keeps only successful reductions and verifies
the final candidate again. It reports input and output byte counts, attempted
deletions and whether it reached the budget. A valid output can be unchanged.
Binary data and malformed strings can prevent token-level reduction.

The input limit is 1,000,000 bytes. Each run has 1,000,000 interpreter steps
and a one-million-pixel and sample limit. The trial count defaults to 96 and
accepts 1 through 512, in addition to the baseline and final verification.
Preview-specific failures, differences in rendered output and errors caught
inside the program are outside this command's scope. Use trusted files in an
isolated environment. Reduced programs can still contain private data and
can exercise code paths that the original program skipped.
