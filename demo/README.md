# PostScript playground

[Open the live editor](https://carstenartur.github.io/JavaPostScript/).
Normal rendering uses the npm version pinned in this directory. Debug mode
uses a TeaVM build of the source revision deployed to Pages. Both run in
a dedicated worker on your device. Each supports JavaScript and Wasm GC.

## Try the debugger

1. Select **Stack lab** and enable **Debug**. The yellow token is the next
   instruction. The stack is shown top first. Step zero is the initial state.
2. Place the caret on `mul` in the procedure and click **Run to cursor**.
   The stack contains `12`, `12`, `/side`. **Step** multiplies the two numbers.
   **Back** returns to the previous instruction.
3. **Play** advances automatically in batches. Choose a larger batch for
   complex drawings. **Pause** stops after the current batch. **Restart**
   returns to step zero without replacing your edits. **Reset** restores the example.
4. **Run to end** shows the completed SVG and final stack. For Stack lab,
   `72.0` is a real number produced by `div`. On errors, go back to inspect
   the operands before the failing instruction.

The inspector shows up to 16 operands and 12 entries from the current
dictionary. Composite values are summarized. It also shows procedure and
dictionary depth, remaining budget, line width, RGB and the current
transformation matrix (CTM). Partial previews include painted paths.

Each step replays the program from the beginning with a fresh interpreter.
Time-dependent results can change. Run to cursor stops on the next visit to
the selected token, including in a loop. A procedure literal is pushed at
its closing brace. Generated code may have no source location. An unreachable
target runs to completion or the execution limit.

Use trusted examples only. Each request has a 5-second worker timeout and
a 100,000-unit interpreter budget. Programs can still exhaust browser memory.
Edits stop playback and clear previous results.

## Local check

From the repository root with JDK 25, Maven 3.9+, Node 24 and Python 3, run

```sh
mvn -Pbrowser -DskipTests package
bash demo/build.sh
npm ci --prefix browser --ignore-scripts
browser/node_modules/.bin/playwright install chromium
python3 -m http.server 8362 --bind 127.0.0.1 --directory demo/site
```

Open http://127.0.0.1:8362/ or run
`node demo/test.mjs http://127.0.0.1:8362/` in a second terminal.
