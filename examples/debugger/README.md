# Debug PostScript from Eclipse or a terminal

[DebugConsole](src/main/java/example/DebugConsole.java) drives the same
[DebugSession](../../src/main/java/io/github/carstenartur/postscript/DebugSession.java)
as the source debugger. Each pause supplies one immutable stop to a Java
method. The console reads commands from standard input. No debugging server,
Eclipse plug-in or native renderer is needed.

## Run in Eclipse

1. Install JDK 25 and use an Eclipse JDT version with Java 25 support and
   Maven integration. In the repository root run *mvn -B install*. The
   matching checkout supplies the new API. The published alpha.6 binary
   predates it.
2. Use **File → Import → Maven → Existing Maven Projects**. Select the root
   project and the project in this folder. Enable workspace resolution so
   you can step into the interpreter. Keep the example's default project
   name *java-postscript-debugger-example* for the shared launch.
3. Set a Java line breakpoint on the first statement in **onStop**.
   Open **Run → Debug Configurations → Java Application → DebugConsole**
   and select **Debug**. The shared [launch](DebugConsole.launch) runs
   [sample.ps](sample.ps) in the example project.
4. In **Variables**, expand *stop*, then *frame* and *trace*. The latter
   contains both operand snapshots, typed entries with origin offsets,
   dictionary events, the active binding and resource summaries.
   Press **F8** to resume Java, then type a command into **Console**.
   Change **Program arguments** to supply a different trusted file.

The Java breakpoint gives direct access to the code behind each stop.
For example, set another breakpoint in *OperandStack.duplicate()* and
enter the procedure in the walkthrough below. For `0 3 {1 add} repeat`,
step into `add` and continue to the next iteration. Operator breakpoints
now run on the debugger virtual thread. Resume that thread to deliver the
next stop to the console. A backward seek can re-execute
earlier Java statements. Always use trusted inputs and follow the
[isolation guidance](../../SECURITY.md). The budget and input size limit
do not sandbox the JVM.

## Desktop regression test

The opt-in desktop job opens the Java editor in an isolated Eclipse SDK
workbench and launches the shared configuration with JDT. It checks the
Java breakpoint and the stop variable, resumes the Java thread, then
sends PostScript breakpoint, continue, next and out commands to the
console. The multiplication must retain the session and produce 144.
The test uses the compiled example and project classpath, without m2e.
On Linux with JDK 25, GTK, Xvfb and xauth, run
`bash integration/desktop/eclipse.sh` after `mvn -B install`.
An optional argument supplies the pinned SDK archive locally.

## Run at the command line

Use JDK 25 in the repository root. The smoke test compiles the example
against the checkout, then checks stepping, a dictionary write, CRLF
locations and different language profiles.

```sh
mvn -B compile
bash examples/debugger/smoke.sh
java -cp "target/classes:$(cat target/core.cp)" \
  examples/debugger/src/main/java/example/DebugConsole.java examples/debugger/sample.ps
```

## Walkthrough

Enter each command on a separate line. A stop precedes the reported
instruction. The first stack entry is the top operand.

```text
break 4:6
continue
over
back
out
inspect
restart
clear
watch write side
continue
inspect
level 1
continue
level 2
continue
quit
```

The first breakpoint stops before *square*. **over** produces 144, **back**
stops before *mul* inside the procedure and **out** returns to the caller.
The watch stops after *side* is defined. The Level 1 run encounters an
undefined *rectfill*. Level 2 includes that operator.

| Command | Effect |
| --- | --- |
| list, inspect | Show numbered source or the current trace, scopes and internal summaries. |
| next, back, restart | Move by a VM instruction or return to step zero. |
| break LINE[:COLUMN] | Toggle a stop at the exact token start, defaulting to the first nonblank column. Lines and columns start at 1. |
| clear, continue | Remove all breakpoints or run to a breakpoint, watch, error or end. |
| over, out | Run to the current or parent call depth. Breakpoints and watches can stop earlier. At top level **out** acts like **continue**. |
| watch ACCESS NAME | Observe one name without its leading slash. Use read, write, delete, scope, mutate or any. For example, `watch scope *` watches dictionary scope changes. |
| watch off | Clear the watch. |
| level 1, level 2, level 3, level compat | Restart with the chosen profile. Keep source breakpoints and clear the watch. |
| help, quit | Print commands or close the session. |

Locations preserve the original bytes, including CRLF. Use textual
PostScript up to 256 KiB. For compound literals, choose the closing brace
where the VM pushes the procedure. A breakpoint inside a comment, in data
or in the middle of a token will not fire. User-defined or generated
instructions may have no source location. The console replaces control
characters with question marks and truncates long summaries after 256 characters.
The sample is an original MIT-licensed fixture.
