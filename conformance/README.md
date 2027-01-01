# PostScript conformance target for version 1.0

**Version 1.0 aims for complete PostScript LanguageLevel 1, 2 and 3
conformance on the JVM, JavaScript and Wasm GC.** This is a release criterion.
The current experimental version still implements a subset. See the
[behavior and limitations](../docs/CONFORMANCE.md).

The normative reference for this project is the [Adobe PostScript Language
Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
including the earlier behavior documented in Appendix A. Use the cited
format specifications for embedded data. No Adobe certification is implied.

## Read the matrix

Run `python3 scripts/audit-plrm.py --matrix` from the repository root.
Each row identifies one requirement in one level. The output expands
[operator and procedure ownership](../docs/language-levels.tsv) and the
[behavior checklist](features.tsv) across levels. For example, the same
operator name can require different results in two profiles. The two
StartData procedures have separate owners. Extensions with no assigned
base level stay in the inventory and outside the standard profile.

The checklist groups behaviors for review. A row is a starting point for
testing all operands, returned values, side effects, errors and limits
described in the referenced section. A registered name or passing example
cannot establish that all these variants work. Appendix A.1 makes the
Level 3 output filters other than NullEncode optional. Device capabilities
must be reported accurately. A host that lacks a trapping engine still
needs the applicable language interface. Host restrictions on files and
execution continue to apply in every mode.

## Reproduce the evidence

```sh
python3 scripts/audit_level12.py
python3 scripts/reference_links.py
python3 scripts/reference_links.py --trace > /tmp/requirements.tsv
```

To browse by name, class, program ID, profile or decision, run the following
in a clean checkout of a published commit. Open the resulting HTML file
locally. Filtering works offline. The links use that revision on GitHub
and the printed PLRM page when a detailed entry is indexed.

```sh
python3 scripts/reference_report.py "$(git rev-parse HEAD)" > /tmp/language-review.html
```

The [Level 1 and 2 review](level12.md) describes the separate reference
index, the optional PDF extraction and the limits of the check. The trace
joins the live matrix, report, [source map](implementation.tsv) and test
IDs. Each source link points to a specification comment at the current
checkout. Classes are grouped by report. They identify where to review
the behavior, without claiming statement coverage. An open row can lack
a source or test. [Format references](formats.md) and
[Chameleon](chameleon.md) supplement the reports.

The metadata check also detects new unclassified Java core files, missing
references and notice drift. The [helper list](../scripts/reference_links.py)
records local diagnostics, host contracts and optimizations. This check
verifies the links. Run the JVM and browser tests separately to check behavior.

## Reviewed bindings

| Review | Bindings | Profile requirements |
| --- | ---: | ---: |
| [Operand stack, logic and ordering](operand-logic.md) | 23 | 69 |
| [Arithmetic and graphics parameters](numbers-graphics.md) | 31 | 90 |
| [Arrays and strings](arrays-strings.md) | 14 | 39 |
| [Dictionaries, access and enumeration](dictionaries-access.md) | 28 | 80 |
| [Coordinate systems and matrices](transformations.md) | 16 | 48 |
| [Types, conversions and random numbers](conversions.md) | 11 | 33 |
| [Control flow and execution](control-flow.md) | 9 | 27 |
| [Path construction and inspection](path-construction.md) | 15 | 44 |
| [Painting and clipping](painting.md) | 8 | 21 |
| [Graphics state, line parameters and device colors](graphics-state.md) | 8 | 24 |
| [Font directories, selection and glyph widths](font-directory.md) | 5 | 14 |
| [Text measurement and positioning](text-positioning.md) | 8 | 21 |
| [Kerning and character mapping callbacks](text-callbacks.md) | 2 | 5 |
| [Font derivation and selection](font-derivation.md) | 3 | 8 |
| [Font registration and lookup](font-registration.md) | 2 | 6 |
| [Named glyphs, outlines and root fonts](glyph-paths.md) | 3 | 7 |
| [Type 3 cache devices](glyph-cache.md) | 2 | 5 |
| [Font cache parameters](font-parameters.md) | 3 | 7 |
| [Glyph cache usage](cache-status.md) | 1 | 3 |
| [CMaps, CID fonts and glyph registration](cmap-cid.md) | 27 | 27 |
| [Named resources and encoding lookup](resource-management.md) | 6 | 12 |
| [Filter construction and reusable streams](stream-filters.md) | 1 | 2 |
| [Image, mask and color planes](image-operators.md) | 3 | 8 |
| [Color spaces, component conversions and transfer](color-transformations.md) | 19 | 41 |
| [Patterns and smooth shading](patterns-shading.md) | 3 | 5 |
| [Screens, halftones and overprint](halftones.md) | 8 | 18 |
| [Graphics state objects and clip restoration](graphics-snapshots.md) | 12 | 26 |
| [User paths and hit tests](user-paths.md) | 16 | 32 |
| [Virtual memory and save boundaries](vm-management.md) | 11 | 25 |
| [User objects and binary object sequences](object-sequences.md) | 6 | 12 |
| [User, system and virtual device parameters](interpreter-parameters.md) | 6 | 12 |
| [File and stream operators](file-operators.md) | 24 | 66 |
| [Page output and device settings](page-devices.md) | 5 | 13 |
| [Execution stack, binding and object comparisons](execution-objects.md) | 5 | 15 |
| [Path conversion and form execution](path-forms.md) | 4 | 11 |
| [System identity and clocks](system-identity.md) | 8 | 19 |
| [Diagnostic output and prompt](diagnostic-output.md) | 6 | 18 |
| [Standalone jobs and virtual executive](job-control.md) | 4 | 11 |
| [Trapping procedure set and plate coverage](separations.md) | 3 | 3 |
| [Built-in encoding vectors](encoding-vectors.md) | 2 | 5 |
| [Type 1 program input](font-programs.md) | 1 | 3 |
| [Error and resource dictionaries](runtime-boundaries.md) | 6 | 14 |
| [FontSetInit procedure](font-interactions.md) | 1 | 1 |
| [ColorRendering procedures](output-pipeline.md) | 3 | 3 |
| Total | 382 | 953 |

## Behavior across bindings

Of 1,104 matrix rows, 1,096 are verified within the documented host
limits. Three device rows are unavailable. [Five remain open](remaining.md).
Compared with the 169 open rows after the encoding and eexec review,
161 now have positive verification and three have a device assessment.
These counts measure review decisions, not a fraction of the language
implemented.

| Cross-operator review | Verified rows |
| --- | ---: |
| [Execution, VM, binary input, files and parameters](runtime-boundaries.md) | 53 |
| [Filter and decoder parameters](filter-parameters.md) | 2 |
| [Paths, graphics, images, functions and shading](graphics-features.md) and [raster clips](raster-clip.md) | 37 |
| [Font interactions](font-interactions.md), [builders](font-builders.md), [encodings](font-repertoire.md) and [descendant selection](font-traversal.md) | 32 |
| [Devices, color pipeline](output-pipeline.md) and [screens](halftones.md) | 19 |
| Total | 143 |

The last column of the matrix and [reviews.tsv](reviews.tsv) links each
verified binding to a comma-separated list of shared test IDs. The audit
checks that the tests exist and apply to the stated profile. At least one
positive program or graphics case is required for every verified
row, including features, dictionary entries and ProcSet procedures. Include negative and boundary cases for every applicable error
and variant in the review. The audit checks references. Reviewers assess
the expectations and completeness of the tests.

Run `python3 scripts/test_audit_plrm.py` to exercise failure cases in
temporary copies of the review data. Normal CI validates the real data via
`scripts/release_metadata.py`.

## Shared tests

The [language programs](../src/browser/test/programs.tsv) and
[graphics programs](../src/browser/test/graphics.tsv) are original MIT
fixtures. Each line contains a unique test ID, its applicable levels,
the expected result and the source. Keep programs on one ASCII line.
Use a hex string for arbitrary bytes. No external fonts or files are needed.

| LanguageLevel | Positive | Expected error | Graphics | Total runs per engine |
| --- | ---: | ---: | ---: | ---: |
| 1 | 1,021 | 822 | 68 | 1,911 |
| 2 | 1,798 | 1,325 | 135 | 3,258 |
| 3 | 1,965 | 1,449 | 197 | 3,611 |

A predicate must leave exactly one
Boolean true. A negative case uses stopped and checks the expected error name.
An unrelated exception fails the test. Graphics cases specify interior pixels
as x,y,AARRGGBB on a transparent 20 × 20 page, counting from the upper left.
They cover winding rules, transforms, clipping, color, masks, image decoding,
form bounds, tile repetition, axial shading, page procedures and
nested color palettes, subpaths and arc direction. They do not measure edge
coverage or overall document accuracy.

### Run locally and in CI

- `mvn -B -Dtest=ConformanceProgramsTest,ConformanceGraphicsTest,LanguageLevelTest,ConformanceInventoryTest test`
  exercises compiled and streaming JVM execution, portable SVG and Java2D.
  The normal CI and quality builds include the suite.
- Run the [browser preview](../.github/workflows/pages.yml) with the commands
  below. It runs on pull requests and main changes involving the interpreter,
  browser source, shared programs or demo. The preview loads the current
  JavaScript and Wasm GC builds through the debug loader in an isolated
  Chromium worker. Playwright supplies the test worker. Nothing is added
  to the published site. Each engine must produce the success mark for
  exactly one true result. Chromium decodes the SVG for pixel assertions.
  The runner also checks name visibility and procedure-set ownership against
  [the level inventory](../docs/language-levels.tsv).

```sh
mvn -B -Pbrowser -DskipTests package
bash demo/build.sh
npm ci --prefix browser --ignore-scripts
browser/node_modules/.bin/playwright install chromium
python3 -m http.server 8362 --bind 127.0.0.1 --directory demo/site &
server=$!
trap 'kill "$server"' EXIT
node demo/test.mjs http://127.0.0.1:8362/
```

### Compare an external implementation

`python3 conformance/compare.py` runs each Level 3 predicate in a separate
local Ghostscript process with no display. It prints a TSV report and keeps
differences visible. Use a trusted checkout. The command needs an installed
`gs` and is independent of the product and its dependencies.

The [paired comparison](../docs/CONFORMANCE.md#runtime-comparison-with-ghostscript)
adds operator dispatch evidence, five isolated CID cases, five compatibility extensions and direct
console and termination probes. The result printer comes from systemdict
so a test redefining `==` cannot hide its own result.

Ghostscript 10.05.1 passed 3,112 of 3,414 shared Level 3 predicates.
See the [Adobe review](../docs/CONFORMANCE.md#adobe-review-of-the-316-original-differences).
The table below groups the other 302 outcomes. A missing
result after control transfers to the interpreter's startup code is
reported separately from a returned false value in the TSV.

| Cases | What differs |
| ---: | --- |
| 17 | Composite selection, bitmap and compact CID resources |
| 11 | Precise screens and file-backed threshold handling |
| 8 | External JPEG table input, malformed parameters and restart policy |
| 29 | Execution, input, resource, file and parameter cases in audit and fileops.audit |
| 25 | Additional font dictionaries, programs and glyph builders |
| 16 | Cross-operator graphics and global page callback access |
| 36 | Rendering intent, virtual device inventory and transfer curves |
| 4 | Spot function sampling on the host lattice |
| 1 | Access after a custom DefineResource callback (see [named resources](resource-management.md)) |
| 3 | Source lifetime in reusable streams (see [filter construction](stream-filters.md)) |
| 3 | Image source access, nonstandard component depth and unequal procedure buffers (see [image operators](image-operators.md)) |
| 6 | Device color queries, color space access and tint, black generation and undercolor removal (see [color transformations](color-transformations.md)) |
| 6 | Standalone startjob checks and start dispatch (see [jobs](job-control.md)) |
| 1 | Host-specific process color count (see [system identity](system-identity.md)) |
| 2 | Unsupported FormType and numeric PaintProc (see [forms](path-forms.md)) |
| 1 | Nested procedure write access after restore (see [execution](execution-objects.md)) |
| 8 | Page snapshot, policy, unsupported settings and parameter validation (see [page devices](page-devices.md)) |
| 3 | Virtual mount, input flush and cyclic output (see [file operations](file-operators.md)) |
| 15 | Parameter values, access and virtual devices (see [parameter groups](interpreter-parameters.md)) |
| 4 | Binary output graphs and unsupported objects (see [object sequences](object-sequences.md)) |
| 6 | User path syntax, bounds, cache limit and transformed strokes (see [case groups](user-paths.md)) |
| 8 | Global snapshots, graphics and clipping boundaries, smoothness and null device (see [graphics state](graphics-snapshots.md)) |
| 3 | Screen query after dictionary installation and invalid type 4 or 5 entries (see [screens](halftones.md)) |
| 8 | Pattern selection, access checks and missing shading entries (see [case groups](patterns-shading.md)) |
| 26 | CMap and CID programs including malformed construction, rearrangements and external font registration (see [case groups](cmap-cid.md)) |
| 2 | Missing FontBBox and read-only input for definefont (see [font registration](font-registration.md)) |
| 1 | Calling a redefined findfont for an already registered selectfont key (see [font derivation](font-derivation.md)) |
| 1 | Error name for an inaccessible procedure passed to cshow (see the [callback review](text-callbacks.md)) |
| 1 | Sign extension on a negative right shift (see the [bitshift review](operand-logic.md)) |
| 1 | Smoothness after initgraphics (see the [graphics review](numbers-graphics.md)) |
| 1 | Empty read-only procedure passed to astore (see the [array review](arrays-strings.md)) |
| 3 | Inaccessible string keys for load and get, and null as a get key (see the [dictionary review](dictionaries-access.md)) |
| 1 | Executable bit of an integer stored in a packed array (see the [attribute review](conversions.md)) |
| 2 | Offending command for a truncated binary token in cvi and cvr |
| 1 | Error name for a nonnumeric source operand of cvrs |
| 20 | Trapping procedure set availability (see [plate checks](separations.md)) |
| 5 | Rearranged font support and error behavior |
| 2 | LZW unit sizes and packing (PLRM Table 3.17) |
| 2 | Error policy for an incomplete Flate row and zero fax columns |
| 2 | User parameter key and value in `$error /errorinfo` (§3.11) |
| 2 | Overflow at an eight-element `MaxOpStack` limit (Appendix C.3) |
| 5 | Page reactivation count, invalid BeginPage, recursive showpage and two parameter error reports (§§6.2.6, 6.2.7 and 8.2) |

For example, the page reactivation test expects a new count of zero
after switching back to a saved page device. Calling `showpage` from
`EndPage` must raise `undefined`. Compare the specification and device
contract before changing a test. The results describe these programs
on one reference configuration. They do not measure overall conformance.

## Release decision

- Run `python3 scripts/audit-plrm.py --require-1-0` to check readiness.
  An open requirement blocks a stable 1.0 release. Ordinary development
  checks validate inventory integrity without asserting completion.
- Record each reviewed row in [reviews.tsv](reviews.tsv) with the exact
  matrix identifier and level. Link a repository-relative Markdown report
  describing the positive, negative and boundary cases, the results on
  all three targets and any independent comparison. Mark a binding
  verified in the registry only after reviewing its complete semantics
  in every applicable level. Enter shared test IDs in the last column.
  Use `-` only for an unavailable capability with external evidence.
- Every device or optional row needs either verification or a reviewed
  explanation of why the capability is unavailable. A missing mandatory
  behavior cannot be waived. The reference inventory itself needs human
  review for omissions before release.
- Keep a visible record of deviations and runtime limits. Test representative
  documents and record resolution, sampling and tolerances separately from
  language tests. A visual match alone cannot close a language requirement.

All original tests and tooling in this directory use the project's
[MIT license](../LICENSE). Follow [CLEANROOM.md](../CLEANROOM.md) for
independently authored inputs and external comparison processes.

### Review of the 177 open rows at fac2cff

[Snapshot with related probes and remaining checks](review-177.tsv).
Each key combines the requirement and level. The baseline contained 151
feature rows, 22 language entries and four ProcSet entries. Of these,
164 were required, twelve device-specific and one optional. Five encoding
rows and three eexec rows gained direct evidence. At that point 36, 58 and 75 rows remained open at Levels 1, 2 and 3
respectively. This historical snapshot predates the reviews above.

A related probe identifies a starting point at the same level. For open
rows the assessment specifies what still needs independent verification.
For example, the color intent probe covers default names but leaves custom
names unresolved. Device-only observations require a capable output target.
ReviewSnapshotTest checks key uniqueness and probe applicability. The
current audit and reviews.tsv remain authoritative as coverage advances.
