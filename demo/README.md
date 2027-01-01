# PostScript playground

[Open the live editor](https://carstenartur.github.io/JavaPostScript/).
Rendering in Compatibility mode without inspection or profiling uses the pinned npm package `@carstenhammer/java-postscript@0.1.0-alpha.6`. Printer examples, virtual device queries, non-default printer settings, debugging,
explicit language profiles, drawing inspection and profiling use the source revision deployed
to Pages. Editor modes run in a dedicated worker on your device and support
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

## Print jobs

[Open the print job viewer](https://carstenartur.github.io/JavaPostScript/jobs.html)
or choose **Print jobs** in the playground. This separate viewer uses engines
built from the deployed source. It runs the built-in
three-page example when opened. **Scan job** should find one color, one gray
and one blank side. Filter for **Blank** and select the result to see page 3.

**Open PS** reads local Document Structuring Conventions (DSC) comments
without executing the file. Choose **Preview** or **Scan job** only for
trusted files. The browser keeps file data local. **Stop** terminates both
preview and scan workers. A failed or cancelled scan discards its provisional
rows. For untrusted jobs,
follow the [isolation guidance](../SECURITY.md).

- **Paper, fonts & limits** selects a fixed A4, Letter or A3 viewport at
  72 dpi. Marks outside the viewport do not contribute to the visible
  coverage. You can map one font name such as Helvetica to a trusted local
  TTF or OTF of up to 1,000,000 bytes. Substitution can change metrics.
  Opening a new file clears this mapping and resets the extended budget.
  **Extended budget** raises the limit from 120 to 600 million steps for
  trusted files. Both budgets use WebAssembly GC for preview and comparison
  when available. If that engine cannot start, the worker loads
  JavaScript before applying the font or running the file. Page jumps and
  comparisons keep the original engine. If a new worker cannot reload it,
  reopen the job to start again. A program error never triggers a retry.
- **Contents** groups long jobs into ranges of 50. Search for a page
  number, DSC label or media name. After previewing, choose a row, type
  a page number and press Enter, or use the arrows. The worker executes
  intervening code to preserve definitions and can replay earlier pages.
  Returning to a recently rendered page restores the original image, even
  after inspecting a difference or isolated paint. The cache holds at most
  eight pages and 16 MiB of RGBA pixels. Opening a file or changing paper,
  font or execution limits clears it.
  When a cursor can resume, a forward jump of more than eight pages also
  tries to cache the preceding page. This allows a quick step back even
  if that page was never shown.
  When a backward jump requires replay, it can keep one later cursor for
  forward resumption (up to one million logical VM units). Some loops and
  copies emit several pages per instruction and require a fresh execution.
  The viewer ignores nested document labels and skips declared data
  blocks. Labels are hints. It hides them when the output count disagrees.
  Page order always follows actual output, including copies and loops.
- **DSC structure** lists up to 256 explicit prolog, setup, resource,
  imported document and trailer markers. Choose one to inspect up to
  384 source bytes at its zero-based offset. Page links are available
  after preview or the first scan results for records inside a page. Conflicting output counts
  suppress those links. No headings are inferred from the page graphics.
- **Scan job** checks every output side in one background execution.
  The scan worker uses WebAssembly GC when available. It can fall back
  to JavaScript during engine startup, before running the job. A document
  error stops the scan. You can preview and navigate during the scan. On the first scan,
  **Contents** shows provisional results as batches arrive. Filter by
  appearance or findings, or search for a reported font or finding code.
  Totals and costs appear only after the entire job succeeds. During
  a rescan the previous complete report stays visible until replaced.
  A preview with analysis uses the same pixels for display and coverage.
  Origin-sensitive graphics retain their original sampling grids, 96 rows
  for previews and 192 for scans. Rounding at edges can therefore differ
  slightly between a preview and the final scan. Simple outline pages can
  use taller strips. The scan adds structured text runs, reported fonts and local
  timings for interpretation and rasterization. Text already converted to
  paths in the source can lack those details. Under **Preflight**,
  click a numbered finding to see the isolated paint on white. It can be
  white itself or covered in the full page. Use **Full page** to return.
- **Job coverage** and **Estimated CMYK** derive channel estimates from
  composited RGB. The browser cannot infer spot separations or physical
  toner use. A colored pixel makes the side color. All-white output counts
  as blank. **Estimate cost** multiplies color and gray counts by your
  respective per-side rates in euros and the number of sets. Rates accept
  six decimal places. Only the total is rounded to cents. This model
  charges no fee for blank sides. Check your device and billing rules.
- **Compare this page** accepts another local PS file. Press **Compare**
  to execute it through the same page number with the same settings. Pink
  marks every changed pixel at 72 dpi. The background is faded grayscale.
  **Full page** restores the original. Other pages need a fresh click on
  **Compare**. **Remove file** drops the second file.

The viewer accepts up to 10,000,000 input bytes and page numbers 1–10,000.
A full scan also has a two-billion-pixel ceiling and an eight-million-character
report limit. The regular operation budget is 120 million. **Extended budget**
raises it to 600 million and the preview inactivity limit from 15 to 120 seconds.
Scans stop after 120 seconds without progress.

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
The editor rejects programs containing NUL. **Reset source** reloads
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
   returns to step zero without replacing your edits. **Reset source** restores the example.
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

**Step over** runs through a call. **Step out** returns to its caller.
A breakpoint or watch can stop either action early. **Resumed** means the
worker continued the live interpreter. JavaScript and WebAssembly support
direct procedure calls, procedure operands of `exec`, `if` and `ifelse`,
`repeat`, `loop`, `for`, `forall`, `pathforall`, `resourceforall`,
`filenameforall`, `kshow`, `cshow` and `execform`. Every enclosing call
must support continuation. **Cached** shows a recorded frame. **Replayed**
starts from the original source, for example inside an image data
procedure, an executable string, a `stopped` scope or a new profile.
A replay can change elapsed times. The calendar remains fixed for the job. Run to cursor stops on the next visit to
the selected token, including in a loop. A procedure literal is pushed at
its closing brace. Generated code may have no source location. An unreachable
target runs to completion or the execution limit.

Use trusted examples only. The two unchanged A4 reports have a 15-second worker timeout. Other editor requests have 5 seconds. All use
a 100,000-unit interpreter budget. Programs can still exhaust browser memory.
Edits stop playback and clear previous results.

### Virtual printer examples

**↻ Restart** starts the current source again and retains edits and breakpoints.
In Debug it stops before the first instruction. **Run to end** continues the
current session and ignores breakpoints and watches. **Reset source** discards
edits and breakpoints.

1. Choose [Printer clock](../examples/debugger/printer-clock.ps) and enable
   **Debug**. Open **Watch changes**, select **Write**, enter `second` and
   press **Continue**. Check the date, time, product, version, revision and
   language level in the dictionary. **Run to end** draws the same time.
2. Open **Virtual printer**. Set a name and a serial number. For a repeatable
   rollover, enter 2026-12-31 23:15:09 UTC and offset 60. Restart and finish
   the program. The local clock reads 2027-01-01 00:15:09.
   Inspect `weekday` (Friday = 5, Sunday = 0), `clockRunning` and `clockType`. Clear the fixed
   time for the host clock. The offset is fixed in minutes. The form accepts
   printable ASCII names of at most 64 characters. Settings stay in this tab
   and are omitted from shared links.
3. [Printer configuration](../examples/debugger/printer-configuration.ps)
   captures the original device before requesting A4 for the report. Inspect
   `page`, `sys` and `caps`. A virtual device accepts custom sizes within a
   continuous range. The lower bound 0+ means a positive size in points.
4. [Interpreter diagnostics](../examples/debugger/interpreter-diagnostics.ps)
   shows the build, limits, usage, resources and operator probes. Inspect
   `fontNames`, `filters` and `colourModels` for up to 64 names each.
   The font list includes standard faces with host metrics and fonts defined
   by the job. Without host fonts the sample reads `none` before the report
   defines its own face. Glyph coverage still depends on the supplied data.
   The embedded Type 3 face is limited to the example character set.

All three programs are standalone. Missing optional features print as
`n/a` or an explicit fallback. Level 1 lacks the calendar query. A printer
without an offset field may use its own local time. No physical printer is
contacted. Counters belong to a virtual printer. Restarting a paused or
finished debugger retains that device. Replacing the worker (including a
mode change, source edit or cancelling a busy job) creates a new device.

### Follow a value

In **Stack lab**, stop at `mul`, take one **Step** and open **Step details**.
The two inputs both read `12` but have distinct slot IDs. Dashed lines
connect them to the new `144`. Solid lines track the same slot through
`exch` or `roll`. Select an entry to see its type, source and origin step.
Motion follows the system's reduced-motion preference. In a long jump the
diagram describes the last instruction, even when the previous pause was
much earlier.

Try this short program with **Debug** enabled.

```postscript
/a [10 20 30] def
/b a 1 2 getinterval def
a b 0 42 put
a 1 get
```

Open **Watch changes**, choose **Object mutation**, enter `a` and press
**Continue**. The store through `b` changes the same backing array. Select
the remaining `a` on the right to see the object and storage IDs. A watch
on `#N` tracks a displayed ID. Prefer the name if the program may take
another path. To stop just after a definition, select **Write** with the
bare name. Use `*` for any matching event. Choose **Off** to clear the
watch. **Run to end** ignores watchpoints.

**Names & changes** shows the next lookup, its active dictionary, the
latest known definition site and up to 32 recent events. **Compare dictionary
entries** finds shadowed names in the readable summaries. Reads include
ordinary name resolution, `load` and dictionary `get`. Binding a procedure
can eliminate later lookups. Writes, deletes, scope changes and instrumented
object stores are observed at VM boundaries. Internal cache updates, every
stream write and a complete undo log are outside this event stream.
After `restore`, the inspector discards uncertain definition sites.

The other tabs show VM units, save depth, allocation mode, graphics and
color state, font and glyph cache information, input position and filters.
The error tab includes the failing instruction where known. The root cursor
can be ahead of the current instruction. Looking at a stream never consumes
its data.

### Inspect operators and language levels

Open **Operator help** and hover over a name, tap it or press **Shift+F1**
at the caret. Stack effects use the top at the right and show one common
form. The optional **Java implementation** switch reveals the source
location for this build. Links to the language reference, project reviews
and examples open separately. A paused lookup at that token takes
precedence over a spelling match. For example, try `/add { sub } def 5 2 add`
and break at the final `add`. Use **Go to definition** to see its local
implementation.

**Language** selects Compatibility or an explicit Level 1, 2 or 3 for the
next execution. **Check syntax** and live checks only scan text. Level hints
are conservative, skip deferred operator uses in procedures and cannot
predict dynamic definitions. To check a trusted program, choose **Run
Levels 1–3**. Each row runs in an independent worker with its own deadline.
A failure with a known offset links back to the source. Try `0 0 10 10 rectfill`
or a guarded `/rectfill where { pop 0 0 10 10 rectfill } if`. Only the
unguarded example needs `rectfill` to exist. Completion describes the path
executed by these profiles. It cannot certify portability to a printer.

[Java and Eclipse walkthrough](../examples/debugger/README.md) ·
[VS Code](../vscode/README.md) · [Session API](../docs/USER_GUIDE.md#step-a-program)

### Compare debugger frames

1. Enable **Debug** and open **Frame history**. Step through **Stack lab**
   or run to a breakpoint, then choose two recorded pauses. The slider
   selects the second frame. Select a first frame to keep that baseline
   while you step. Differences show the top 16 operands, procedure calls,
   dictionary entries by stack position, line width, RGB and CTM.
2. **Track pixel** lets you click a point in the preview. Each swatch
   samples the white-backed SVG at that point in a recorded frame. Choose
   a swatch to compare its frame. Skipped instructions between pauses have
   no sample. The displayed RGB reflects browser rasterization.
3. **Show next instruction** selects the target frame's next token.
   **Replay selected step** runs the source again at that step. Timing or
   other non-deterministic inputs can change the result. With **Inspect
   drawings** enabled before recording, **Inspect current paint** looks up
   the tracked point's drawing and source chain in the live render.
4. **Clear history**, editing, restarting and changing modes discard the
   local snapshots. Up to 48 pauses are retained, fewer for large previews.
   The comparison uses the debugger's displayed values, which can be
   shortened or restricted. Large comparisons show up to 200 rows.

## Profile a program

See [timing, procedure calls and graphical breakpoints](PROFILING.md)
to follow a slow drawing or pause on a specific output page.

Enable **Profile** and select **Profile lab**. If the example is already open,
press **Render**. On a phone, scroll past the preview to the report.

1. Choose **Show peak**. The editor selects `array` on line 3. Creating
   1,000 slots costs 32 + 8 × 1,000 = 8,032 logical VM units. Dropping
   the reference with `pop` leaves the charge in place. The next line's
   `restore` rolls back that local allocation.
2. Select **Most VM released** to find that line. Choose any line number
   to select its first executed token. **Hits** counts instruction visits,
   including operands. **Work** counts budget units between successive
   instruction and procedure boundaries. An operator can spend many units
   on one visit. A callback has its own instructions. The calling token
   resumes accumulating work when its callback returns.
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
| After output page | `2` | After the second explicit page emission, counting copies. |
| Paint at point | `80,80` | After a new drawing covers the page point. |
| Paint in sampled area | `20,20,40,40` | After a drawing covers a cell center of the 5 × 5 sample grid. |

Thresholds fire when the value crosses upward. Continuing past a hit waits
for a new crossing. Binding watches compare the resolved scalar value or
composite identity. They do not detect edits inside an unchanged dictionary
or array. A condition reached by the final instruction appears at completion.

### Reading a profile

- VM totals, peaks and positive and negative changes are samples at interpreter
  instruction boundaries. A transient allocation inside one operator can
  escape observation. Glyph and user-path cache bytes are modeled separately.
  SVG bytes measure the UTF-8 output. Times include debugger overhead and
  can round to zero. Use a host profiler for actual heap use and allocations.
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
to try a prediction, then use **Reset source** to restore the original exercise.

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
