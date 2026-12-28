# PostScript playground

[Open the live editor](https://carstenartur.github.io/JavaPostScript/).
Normal rendering uses the pinned npm package `@carstenhammer/java-postscript@0.1.0-alpha.6`. Debugging,
drawing inspection and profiling use a TeaVM build of the source revision deployed
to Pages. All modes run in a dedicated worker on your device and support
JavaScript and Wasm GC.

## Quick start on desktop and phone

| Goal | Action | Expected result |
| --- | --- | --- |
| Identify a repeated drawing | Select **Stack lab**, enable **Inspect drawings**, then **Render**. Click or tap the lower-left square. | The preview reports `rectfill` on line 7, occurrence 3. |
| Read its source on a narrow screen | Tap **Show source** below the preview. | The editor scrolls into view with the painting instruction highlighted. |
| Find every use | Choose **All occurrences** under the preview. | All four squares are highlighted. |
| Examine the operands | Select the lower-left square again and choose **Debug before**. | The preview contains the first two squares. The next operator is `rectfill`. |
| Inspect the result | Choose **Step**. | The third square appears. |

On phones the editor, optional stack inspector and preview are stacked.
Selecting a mark leaves the preview in place on touch devices. Use
**Show source** to move to the editor and tap the text to start editing.
For thin paths or overlapping shapes, use **Browse drawings** and **Next hit**.
If **Debug** is already on, use **Run to end** in place of **Render**.
Opening a file or changing the inspection mode can clear the preview.
Render again to rebuild its drawing map.

## Open a file

Use **Open PS / EPS** to load a trusted textual `.ps`, `.eps` or `.epsf` file
up to 256 KiB. Opening reads the file locally without running or uploading it.
Choose **Render** for normal rendering or enable **Debug** and step through it.
The preview uses DSC HiResBoundingBox or BoundingBox, including trailer values,
and falls back to 612 × 792 points for files without usable bounds. The debugger
shows the current page or the last completed page after showpage.

The editor maps each byte to a Latin-1 character. It retains original line
endings until editing, then uses LF. This can affect byte-counted data.
DOS EPS can wrap the program in a file up to 16 MiB. Only the PostScript
section enters the editor (still limited to 256 KiB). The file note shows
its starting byte. Offsets refer to this section. Save the original TIFF
or WMF preview separately if needed. Preview bytes are never executed.
The editor rejects programs containing NUL. **Reset** reloads
the in-memory original. Selecting another example replaces the current file.

## Format and check source

Use **Format** (Shift+Alt+F) with a selection or the whole document. Choose
2, 4 or 8 spaces. Formatting indents procedures, arrays and dictionaries,
adjusts padding inside braces and breaks long single-line procedures at the
braces. **Undo format** restores the original bytes until the next edit.
**Auto indent** adds indentation on Enter. Formatting preserves line endings,
literal bytes, comments and DSC headers. It declines incomplete structures
and likely byte-sensitive input, including currentfile, eexec, StartData,
dynamic conversion and embedded data. This conservative check cannot prove
that an arbitrary PostScript program is insensitive to whitespace.

**Check syntax** runs in a separate worker without executing PostScript.
**Check as I type** waits 350 ms after an edit. Red marks flag invalid strings,
delimiters and procedure structure. Amber marks suggest possible operator
typos, dynamic mark mismatches and stack underflow in a known straight-line
prefix. Procedures, dictionaries and executable strings can change what a
name does. Select a problem to jump to its line and column. The list shows
up to 100 static diagnostics plus an execution failure when available.
The interpreter remains authoritative at run time.

Try these short inputs separately. **Check syntax** never runs them.

| Input | Meaning | Example fix |
| --- | --- | --- |
| `/box { 0 0 5 5 rectfill` | Red, the procedure is incomplete. | Add `} def`. |
| `1 add` | Amber, a second operand appears to be missing. | Use `1 2 add`. |
| `currentfile read A` | Analysis stops when program text may turn into input bytes. | Keep the original file unchanged and inspect it manually. |

Use **Undo format** before any further edit to restore the previous text.
Formatting clears the current trace and breakpoints, just like typing.

## Follow a drawing back to its source

1. Choose **Stack lab**, check **Inspect drawings** and press **Render**.
   The source build runs once in the debug worker. Click the lower-left
   square. It is the third visit to the same rectfill token.
2. Yellow marks the painting instruction, blue the contributing path, green
   relevant style and transform operations, and violet the callers. The
   coral overlay is separate from the downloadable SVG. **Next hit** cycles
   through overlapping marks, starting with the frontmost one.
3. **All occurrences** selects drawings associated with that source token.
   Move the caret to a path command, style change, procedure call or paint
   operator and choose **Find from cursor** for the reverse direction.
   **Browse drawings** and **Next hit** also work from the keyboard.
4. **Debug before** or **Debug after** replays to the selected occurrence.
   Ordinary picking only queries the retained page. Edits invalidate the
   page, highlights and pending requests.

An occurrence is a visit to a source token. One visit can emit many marks,
such as glyphs. Generated instructions can lack a location. The caller
is used when available. Modified procedure cells may still point to the
original slot. Hints cover the most recent 64 path contributions, 16 matrix
changes, current stroke and color settings and 32 inner calls, with 262144
auxiliary entries per run. These explain graphics state, not the origin of
every computed operand. Source hints may be incomplete for patterns, changed
matrices within a path and generated programs. Clips and fill rules are
tested geometrically. Curves, hairlines, antialiased edges, interpolated
alpha and analytic shadings can differ at pixel boundaries.

## Try the debugger

1. Select **Stack lab** and enable **Debug**. The yellow token is the next
   instruction. The stack is shown top first. Step zero is the initial state.
2. Place the caret on `mul` in the procedure and press **F9** or click
   **Breakpoint**. Select **Continue** to stop before the multiplication.
   The stack contains `12`, `12`, `/side`. **Step** multiplies the two numbers.
   **Back** returns to the previous instruction.
3. **Play** advances automatically in batches. Choose a larger batch for
   complex drawings. **Pause** stops after the current batch. **Restart**
   returns to step zero without replacing your edits. **Reset** restores the example.
4. **Run to end** shows the completed SVG and final stack. For Stack lab,
   `72.0` is a real number produced by `div`. On errors, go back to inspect
   the operands before the failing instruction.

Set up to 256 breakpoints. **Continue** and **Play** stop before the next
hit, including repeated calls and loops. Click a marker to remove it, or use
**Clear all**. **Run to cursor** adds a temporary stop for that run.
**Run to end** skips breakpoints. Restart keeps them. Editing or replacing
the source clears them.

The execution stack lists all active procedure frames with call site and
instruction position, innermost first. Choose any dictionary from the stack
to search all its readable entries, including systemdict, globaldict and
userdict. Restricted contents stay hidden. The operand panel shows the top
16 values. Composite values are summarized. The inspector also shows the
remaining budget, line width, RGB and current transformation matrix (CTM).

Each step replays the program from the beginning with a fresh interpreter.
Time-dependent results can change. Run to cursor stops on the next visit to
the selected token, including in a loop. A procedure literal is pushed at
its closing brace. Generated code may have no source location. An unreachable
target runs to completion or the execution limit.

Use trusted examples only. Each request has a 5-second worker timeout and
a 100,000-unit interpreter budget. Programs can still exhaust browser memory.
Edits stop playback and clear previous results.

## Profile a program

Enable **Profile** and select **Profile lab**. If the example is already open,
press **Render**. On a phone, scroll past the preview to the report.

1. Choose **Show peak**. The editor selects `array` on line 3. Creating
   1,000 slots costs 32 + 8 × 1,000 = 8,032 logical VM units. Dropping
   the reference with `pop` leaves the charge in place. The next line's
   `restore` rolls back that local allocation.
2. Select **Most VM released** to find that line. Choose any line number
   to select its first executed token. **Hits** counts instruction visits,
   including operands. **Work** counts budget units between successive
   instruction boundaries. An operator can spend many units on one visit.
   A callback has its own instructions. Work between visits goes to the
   preceding token, so costs do not double count a procedure and its body.
3. Filter **Resources** for `Garamond`. The interpreter selected `Times-Roman`.
   Follow the line number to the request. The example only selects this font.
   A text operation appears separately when the program actually uses it.
4. In **Graphics state**, inspect the transformed axes, the green intersection
   of active clipping paths, and the line sample. Change the rotation, line
   cap or dash and render again. The diagrams leave the downloaded SVG intact.
5. Choose **Pin baseline**, change `4 setlinewidth` to `12 setlinewidth`
   and render again. Red pixels identify changes. The table shows current
   minus baseline. Use **Discard baseline** to release the reference.
6. **Export JSON** saves the current measurements, source offsets, resource
   names, step, engine, viewport and completion status. Review the names
   before sharing. The export excludes the program, SVG and stack values.

### Stop on a condition

Enable **Debug** and **Profile**. Restart, select **Pause on**, then
use **Continue**, **Play** or **Run to cursor**. Ordinary breakpoints
still apply. **Step**, **Back** and **Run to end** ignore conditions.

| Condition | Example | Stop |
| --- | --- | --- |
| VM reaches | `8000` | Immediately after the allocation in Profile lab. |
| Binding changes | `side` | After the definition in Stack lab. Enter the name without a slash. |
| Before operator | `rectstroke` | Before each rectangle in Profile lab, including bound operators. |
| Drawing count reaches | `2` | After two drawings have accumulated on the current page. |

Thresholds fire when the value crosses upward. Continuing past a hit waits
for a new crossing. Binding watches compare the resolved scalar value or
composite identity. They do not detect edits inside an unchanged dictionary
or array. A condition reached by the final instruction appears at completion.

### Reading a profile

- VM totals, peaks and positive and negative changes are samples at interpreter
  instruction boundaries. A transient allocation inside one operator can
  escape observation. Glyph and user-path cache bytes are modeled separately.
  SVG bytes measure the UTF-8 output. Use a host profiler for actual heap
  residency, allocations or elapsed time.
- The resource table groups operations by kind, name and resolution, with
  the first source offset. It includes requests, font selection, text and
  measurement operations, images, forms, patterns, shading and explicit
  resource lookups such as CMaps. Equal labels can cover multiple objects.
  It is not a census of individual glyphs or every internal dependency.
- Reports keep up to 4,096 line buckets plus one for generated or excess
  locations, 512 resource groups and 96 characters per label. The panel flags
  truncation. Total work and VM counters remain available. Offset −1 means
  the original source location is unavailable.
- The graphics view shows the current state at the halt. After a page break
  the preview can still show the last completed page. The axes share a scale,
  with the origin listed in the CTM. Stroke samples use bounded widths.
  The view omits complex clips over 32 layers or 1,024 segments and long or
  extreme dash patterns.
- Only completed runs can be pinned or compared. The comparison uses the
  preview page on white at 512 pixels on the longest side. It requires equal
  page bounds for pixel differences. A zero count says the sampled pixels
  match at that scale. The table compares job-wide costs and preview size.
  Keep the same engine and limits for like-for-like measurements. The pinned
  preview stays in this tab across edits until discarded or the tab reloads.

[Java profile example](../docs/USER_GUIDE.md#profile-a-replay)

## Implementation and performance checks

The editor reuses the offset-preserving tokenizer for highlighting,
formatting and diagnostics. The operator inventory is generated from Java.
The npm rendering worker and package pin stay unchanged. Only the optional
source build calls `Interpreter.inspect`. The interpreter selects a recording
graphics state at job creation. It observes actual emissions including page
clears and captures path history across graphics saves. The normal graphics
model, document-core and SVG format carry no trace fields. An
`InspectionSession` keeps a single immutable page and its parallel origins.
Geometry queries have a separate work limit and use the portable path and
stroke implementations. The demo discards the session with its worker.

The [Java inspection example](../docs/USER_GUIDE.md#trace-a-drawing-to-its-source)
uses the same page coordinates and occurrence numbers. The
[matched rendering report](../benchmarks/playground-rendering.md)
records the measured scope and uncertainty.

For a matched performance comparison build two clean checkouts with
`mvn -B -ntp -Pbrowser -DskipTests clean package` on Linux. From the
candidate checkout run `python3 benchmarks/normal_svg.py ../baseline .` with
JDK 25 and Node 24. The optional **Compare normal rendering** workflow also
accepts a baseline SHA. For same-repository PRs only the opening event with
`[compare-render]` in the title requests the comparison.

One CPU runs the two revisions in alternating ABBA and BAAB blocks, using
the same input order, 100000 interpreter units per job and identical
warmup and measurement counts. The probe checks every SVG for equality.
CPU and elapsed time exclude startup, loading and comparison. Java also
reports main-thread allocated bytes. A ratio above 1 means the candidate
took more time or allocated more bytes. A confidence interval crossing 1
leaves small differences unresolved. These are warm engine measurements,
not page load or interactive latency measurements.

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

To exercise source navigation in Chromium on desktop and a touch-enabled
390 × 844 phone viewport, run this against the local server.

```sh
node demo/check-site.mjs http://127.0.0.1:8362/
```

The Pages build stamps the deployed commit in the document head. A main
branch push with `[check-live]` in the commit message or a manual Pages
run with **check_live** enabled verifies the published URL after deployment.
The check uses desktop Chromium and phone profiles in Chromium and WebKit.
It checks the commit, pinned npm version, rendering, formatting, diagnostics,
selection in both directions, visibility of the selected token, debugger
stepping and horizontal overflow. It also opens a paused debugger link,
runs the stack exercise and verifies the result of 260. The workflow retains
screenshots from Stack lab for three days.
The phone profiles require a trusted touch event on the preview and the
correct drawing selection. The browser's reported maximum touch count is
logged for diagnosis. These profiles emulate touch and viewport size.
Testing device speed and native keyboards requires a physical phone.

For a direct check of a deployed revision without publishing again, use
the full SHA of the Pages build and an output directory.

```sh
browser/node_modules/.bin/playwright install chromium webkit
node demo/check-site.mjs https://carstenartur.github.io/JavaPostScript/ "$SHA" /tmp/playground-views --webkit
```

To test only WebKit, replace `--webkit` with `--webkit-only`. When the base
commit is already live, a same-repository PR opened with `[live-webkit]`
in its title also runs this check on the public URL during preview. This
tests the PR's verification script against the published base, without
deploying the PR. The check fails if a different revision is served.

## Sharing a debugger exercise

Open a program or edit it, then choose **Copy debug link**. If the browser
blocks clipboard access, copy the displayed URL manually. The recipient
can read the code before choosing **Step** or **Run to end**. Changing the
engine also leaves a linked program paused. Only run code you trust.

A matching built-in exercise uses a short `#lesson=` identifier. Other
programs use percent-encoded source in `#debug=`. No remote program URL
is fetched. A link contains source only, excluding breakpoints, file names,
previews and execution state. Anyone with the link can read it, including
through browser history or email. Avoid confidential material. The generator
limits links to 8192 characters and rejects NUL bytes. Use a file for larger
programs or if an email client truncates the link.

### Classroom examples

Use these exercises to teach or explore PostScript. Open a link, choose
**Step**, and watch the operand stack and drawing change. Edit the program
to try a prediction, then use **Reset** to restore the original exercise.

#### Stack and control flow

- [Stack arithmetic](https://carstenartur.github.io/JavaPostScript/#lesson=stack)
- [Variable assignment](https://carstenartur.github.io/JavaPostScript/#lesson=assignment)
- [Doubling a number](https://carstenartur.github.io/JavaPostScript/#lesson=double)
- [A single condition](https://carstenartur.github.io/JavaPostScript/#lesson=if)
- [Two branches](https://carstenartur.github.io/JavaPostScript/#lesson=ifelse)
- [Absolute value](https://carstenartur.github.io/JavaPostScript/#lesson=absolute)
- [Counted repetition](https://carstenartur.github.io/JavaPostScript/#lesson=repeat)
- [Exiting a loop](https://carstenartur.github.io/JavaPostScript/#lesson=loop)
- [Summing a sequence](https://carstenartur.github.io/JavaPostScript/#lesson=for)
- [Converting inches to points](https://carstenartur.github.io/JavaPostScript/#lesson=inch)

Try changing the initial value of `x` from negative to positive in the
two-branch example. Step through `ifelse` and see which procedure runs.

#### Graphics

- [Drawing a square](https://carstenartur.github.io/JavaPostScript/#lesson=box1)
- [Line fan](https://carstenartur.github.io/JavaPostScript/#lesson=fan)
- [Reusing a drawing procedure](https://carstenartur.github.io/JavaPostScript/#lesson=box2)
- [Color gradient](https://carstenartur.github.io/JavaPostScript/#lesson=fancolor)
- [Random squares](https://carstenartur.github.io/JavaPostScript/#lesson=box4)
- [Circular arcs](https://carstenartur.github.io/JavaPostScript/#lesson=arcs)
- [Clipping a fan](https://carstenartur.github.io/JavaPostScript/#lesson=fanclip)

Compare the color gradient with the clipped fan. Both draw the same lines.
The clipping path determines which parts remain visible. The random squares
exercise uses a fixed seed so you can replay the same drawing.

#### Checking the exercises

The browser suite checks the built-in exercises and expected errors offline.
To include external examples, run `COURSE_TEST=true node demo/test.mjs http://127.0.0.1:8362/`
against the built site. The [integration test](lessons.test.mjs) records
the sources and checks sharing, debugging and rendering in JavaScript and
WebAssembly. Downloaded files are not included in the published site.
