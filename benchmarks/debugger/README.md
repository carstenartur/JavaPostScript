<!-- SPDX-License-Identifier: MIT -->
# Warm JVM comparison for forward stepping

How long does it take to inspect every step of one short PostScript
program? [WarmDebug.java](WarmDebug.java) compares two APIs from the
same checkout in the same warmed JVM.

* **Replay** requests each frame with `Interpreter.debug(source, step, -1)`.
* **Session** opens one `DebugSession` per traversal and calls
  `seek(Request.at(step))` at each stop. The session also produces the
  typed trace and interpreter summaries.

## Run locally

Use Bash, JDK 25, Maven and Python 3.8 or newer from the repository root.

```sh
mvn -B compile
bash benchmarks/debugger/run.sh
```

The runner uses `target/classes` and the Maven-generated `target/core.cp`.
To test an archived build, set `JPS_CLASSES` to the compiled classes
directory and `JPS_CORE_CP` to its matching classpath file. Use absolute
paths. Each invocation prints a new temporary directory containing
`environment.txt`, `validation.log`, `pairs.csv` and `summary.txt`.
Keep these files with the revision, machine details and concurrent load
when sharing a result.

## Three nested procedure calls

Run `bash benchmarks/debugger/run.sh --nested` to inspect 158 stops.
The outer procedure invokes a middle procedure three times. Each of those
invokes an increment procedure five times. The benchmark calls the outer
procedure three times, verifies a maximum depth of three and requires all
157 forward transitions to resume. Keep these results separate from the
default workload below.

## Loops and path callbacks

Run `bash benchmarks/debugger/run.sh --callbacks` for nine iterations
of `repeat` with two `pathforall` callbacks each. The check compares all
149 frames and requires 148 resumes at a maximum depth of two.

## Read the results

The synthetic source defines `/n 0 def` and repeats `/n n 1 add def`
25 times. One traversal requests 129 frames, from step zero through
completion after 128 top-level instructions. Before timing, each JVM
checks equality of every complete frame and verifies all 128 resumes.
Timed traversals check the step, completion, call depth and failure status,
and accumulate the same checksum of frame fields including the operand
stack, dictionaries and remaining budget. A mismatch fails the run.

Each traversal includes a fresh interpreter, all frame requests and the
checks. Session timing includes opening and closing it. The source string
is prepared once. Three JVMs run sequentially with a fixed 384 MiB heap
and `-XX:ActiveProcessorCount=2`. Each JVM runs 10 warm-up pairs (negative
pair numbers in the CSV), then 12 measured pairs. Each API runs 32 full
traversals per pair. The starting API alternates across pairs and JVMs.

The CSV times are **mean milliseconds per complete traversal** within
each batch. The summary gives medians, quartiles and ranges over measured
pairs only. A `replay_over_session` ratio above 1 means the session took
less time in that pair. The summary computes the median of those paired
ratios. Inspect the individual JVMs and spread on busy hosts.

This local probe covers forward stepping through dictionary operations
and arithmetic or the selected callback workload. Backward seeks can require replay.
Rendering, browser interactions, cold starts and other interpreters are
outside its scope.
