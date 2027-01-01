# Architecture

## Dependency rule
The portable interpreter uses java.base and the portable part of
[document-core](docs/document-core.md). GraphicsModel retains PostScript
semantics. PostScriptPage replays its drawings through the shared Page
contract. Java2DRenderer uses the desktop PostScriptRasterizer adapter over
the same ScanConverter as the portable rasterizer. Device inks, PostScript
image sources and the specialized desktop PNG encoder stay in JavaPostScript.
The core has no runtime Maven dependencies and does not import either
interpreter. AFP is a sibling consumer, not a runtime dependency.

Source -> Lexer -> Interpreter -> GraphicsState -> immutable GraphicsModel.Page -> PageRenderer<T> -> output

## Responsibilities
- Lexer: lexical analysis, source offsets and token limits.
- Interpreter: execution, operand and dictionary stacks, operator semantics and shared execution budget.
- GraphicsState: graphics semantics and path construction.
- GraphicsModel: immutable output data, page coordinates (y up), no renderer types.
- Viewport: explicit output bounds in points; adapters must not infer bounds.
- PageRenderer: typed output adapter contract.

## Resource advertising

`Interpreter.capabilities()` exposes an immutable `ResourceCapabilities`
snapshot of the language profile, filter names, font types and halftone
types. `ResourceManager` uses the same rules for implicit resource lookup
and enumeration. Host decoders contribute capabilities without being called
during discovery. Mutable resources, scope and restore handling belong to
the job. See [profile selection](COMPATIBILITY.md#select-a-language-profile).

## Operator execution

The guarded entry point handles errors and counts each opcode once. It
dispatches to 18 methods grouped by semantics, including streams, fonts,
composite objects, graphics, color and control flow. They share the same
job state and budget. This keeps individual methods smaller for JVM
compilation and avoids allocating a handler per instruction. New operators
need a dispatch entry and a matching case in their group.

PsNumbers converts tokens for compiled code, streaming input and numeric
string conversions. EexecInput handles binary and hexadecimal framing
without buffering the entire font program. Type1Cipher remains independent
of both the lexical cursor and the input representation.

## Decisions and limitations
The interpreter and its FOP and ImageIO adapters use the same
[Document Core BOM](DEVELOPMENT.md) as AFP. The default Maven artifacts
remain thin. Each optional `standalone` plugin assembly embeds the
interpreter and shared dependencies for a dedicated desktop installation.
The shared input SPI identifies PostScript by its execution effect.
Hosts must decide which effects to allow before processing a job.

Paths use page coordinates. Strokes retain the painting CTM for anisotropic
scaling. Singular strokes are rejected. Hairlines use device-width painting
in SVG and Java2D and a nominal one-point outline for geometry. The
[conformance notes](docs/CONFORMANCE.md) describe device and error limits.
The interpreter's operation and allocation limits do not isolate untrusted
jobs. See [host controls](SECURITY.md).

## Streaming input and bounded decoding

The byte-stream lexer uses a sliding byte array, preserving absolute source
positions and raw read/lexical lookahead. Raw reads consume buffered
lookahead before consulting the supplier. Token slices use ISO-8859-1
for one-to-one byte mapping. The scanner releases oversized windows after
consumption. Large active literals may still require
memory proportional to that literal. The EPS file adapter makes two bounded
passes (including `(atend)` metadata); a caller must keep the file stable. DSC
metadata lines are limited to 64 KiB; ordinary image-data lines are skipped in
the metadata pass. Input streams are caller-owned. Read-only decoders are
incremental, charge encoded and decoded bytes against the interpreter step
budget, cap the number of filters per execution and close decoder resources on
success or failure. Currentfile data and filters do not grant filesystem access.

The interpreter alone transfers ownership of freshly allocated raster buffers
into the immutable model; public constructors and sample-array getters remain
defensive. The page sink allows callers to process and release completed pages.
The model retains a single page until showpage; caller-owned output, large
individual literals, complex paths, and large pages still need independent
resource and geometry limits. DeviceCMYK is represented as samples by default and converted by an unprofiled
fallback in renderers. Optional host-provided `CmykColorTransform` converts
paths and image samples into the same RGB model, preserving original vector
components for PostScript queries. The Java2D adapter supplies an ICC-backed
implementation. The core also supports selected CIEBased spaces and
bounded rendering dictionaries as described in [conformance](docs/CONFORMANCE.md).

DCT parsing and allocation limits are in the core; the optional `DctDecoder`
port leaves the JPEG codec in the adapter. TIFF and PNG prediction stages
compose with Flate/LZW without exposing filesystem access. The PDF adapter
consumes the same page model and has independent byte and object limits. Its
streaming document writer retains cross-reference offsets, page ids and the
current page content rather than holding all pages. The PDF and ICC adapters
are not intended to provide a security sandbox for hostile files.


## Extended execution and browser boundary

The Type 1 input scope temporarily puts systemdict on top of the dictionary
stack. A finally block reinstates both the input cursor and dictionary
stack on normal or exceptional exit. The original dictionaries remain
shared so authorized mutations persist. String views share bytes, while
readability, writability and executability are properties of a view.
The undo log tracks local references and excludes raw string contents.

ImageSamples centralizes packed component extraction for ordinary and
color-converted images. Each component stream has independent row alignment.
Both paths retain encoded sample values until decode or color conversion.

The virtual file policy is a host-created in-memory capability; it never
interprets PostScript names as OS paths. Virtual files own cursors and bounded
output buffers, and filters can share lexical/raw cursors. Resource dictionaries
have execution-local lifetimes and use the VM undo journal. Logical allocation
and operation budgets remain separate; caught language errors cannot swallow
hard execution limits.

Page-device metadata travels through the immutable Page record. Tiling fills
execute the PostScript paint procedure in isolated graphics checkpoints; binary
masks become bounded run rectangles and pattern strokes use a stroke-outline
provider. ContinuousShading is an immutable analytic drawing operation.
PDF emits native Gray/RGB/CMYK function, axial, radial, triangle and patch mesh shadings;
SVG and Java2D sample the same analytic parameterization. The shading interface
separates continuous functions, triangle meshes and Coons/tensor patches; Type 4 calculator
functions have a restricted stateless evaluator with separate limits. Explicit ICC profiles are serialized in native PDF shading color spaces, while
custom transforms without profiles use bounded raster output. ClipPathResolver and FontMetricsProvider keep desktop
geometry/font implementations outside the interpreter. The portable polygon arrangement and stroke expansion, TrueType glyf and OpenType CFF1 outline
reader and sequential/progressive JPEG decoder supply bounded AWT-free
alternatives. Curve flattening and stroke expansion are approximate. Parser/geometry limits are not a hard sandbox.

### Pause, inspect and resume

`Interpreter.debugger` creates a single-client `DebugSession`. Execution
uses the same cursor, opcode dispatcher, language profile and budget as
`debug`. `DebugObserver` attaches only to a session. `OperandTrace` labels
stack occurrences separately from composite objects and backing storage.
The ordinary stack keeps its unboxed representation. No debugger command
is inserted in the PostScript source. Public stops contain immutable
summaries. The browser sends the versioned trace header, optional profile
and existing frame payload as a single response.

A JVM `DebugSession` owns at most one paused job. `LiveDebug` runs ordinary
forward inspection on a virtual thread. Two one-shot futures hand off a
stop and the next request. The worker waits before dispatch, so nested
files, loops, error handlers, image sources and graphics cleanup retain
their Java locals. Close or replacement sends a cancellation, waits for
unwinding and closes the filters. An earlier breakpoint window, reverse
navigation or a new drawing or profiling collector starts a fresh job.

The single-threaded `portableDebugger` keeps the scanned token and cursor.
Each tracked procedure retains the compiled body, entry revision, caller
and return action. A loop advances its cursor before entering the callback.
On resume the innermost child returns inside its original loop boundary,
then the next iteration starts. An `exit` therefore still reaches the
nearest loop. Form and text callbacks defer graphics or font restoration
until return or exceptional exit. Untracked Java scopes invalidate the
whole continuation. See the [browser coverage](demo/README.md) and
[step comparisons](src/test/java/io/github/carstenartur/postscript/CallbackResumeTest.java).
The browser may answer an exact step from a cache of at most 24 serialized
frames and two million UTF-16 code units. Source, language profile and
viewport are part of the cache identity. Conditional stops, drawing selection
and profiles bypass the cache.

A trace exposes 16 operands and up to 16 consumed IDs, a rolling window
of 4,096 labels, up to 4,096 object or storage IDs, four MiB of estimated
direct backing storage, 2,048 definition sites and 32 events. These are
independent diagnostic bounds, not a heap quota. Missing IDs, unknown
offsets and truncated observations are surfaced explicitly. The renderer
and the virtual memory undo log never rely on the observations.

`scripts/operator_catalog.py` joins the project's level matrix, reviewed
source anchors, test locations and PLRM page numbers at build time.
`operator-info.js` uses the catalog for both browser and VS Code.
Static help never evaluates a program. Only a VM stop can identify the
binding at an executed call. [Debugger examples](examples/debugger/README.md)
use the same Java API.

### Browser compilation

The optional browser Maven profile uses TeaVM to compile the existing core and
SVG adapter into JS and Wasm GC; it uses separate build output from the regular
JVM artifact. No Java2D dependency is reachable from the portable entry point.
The npm wrapper validates the caller viewport, preserves raw bytes and exposes
a module-worker integration. Browser package creation is manual rather than an
automatic additional CI workflow.

## Execution and output boundaries

The interpreter keeps PostScriptRandom at job scope. VmSave restores
packing, global allocation, object format, user limits and cache thresholds.
It checks retained stack depths before applying a saved configuration. Streaming lexers consult the active binary mode at each
token boundary. Composing a CID font builds an immutable CMapIndex by code
width. Disjoint intervals use binary search. Overlaps preserve reverse
definition order and ordinary mappings precede notdef fallback ranges.
CidGlyphMap resolves segmented data through VM access checks.
MaskResampler samples color and coverage independently before rendering.
A per-interpreter mask policy can force nearest coverage for target devices
that ignore the interpolation hint. It leaves color sampling unchanged.
SampledCmykTransform implements the same color conversion interface as host
transforms. The browser receives a bounded table of RGB samples, keeping ICC
parsing and the choice of profiles outside the portable runtime.

The state machine owns name lookup, access checks, restore and the work budget.
BinaryObjectWriter traverses a graph with identity maps and emits records before
file I/O. CieColor handles matrix arithmetic, white adaptation and table
interpolation. The interpreter supplies access checks and charges each corner
of a table lookup. Type 1 and embedded TrueType glyph entries share a job-local
logical budget. Writing mode, glyph ID and the request for outlines distinguish
cache entries. Changing font data or reclaiming caches invalidates both families.

PdfArchive contains JVM-only ICC and metadata policy. PdfRenderer owns page
objects, streams and cross references for both modes. No ICC file access or
veraPDF dependency enters the portable core. The CLI stages archive files and
the host chooses whether and when to validate them. See the [archive guide](docs/USER_GUIDE.md#archive-output-on-the-jvm).

`Interpreter.State` coordinates font resolution, device configuration,
save and restore, access checks and resource budgets for a single job.

BinaryObjectReader now owns record boundaries, byte order, cycles and shared
storage. Its Runtime interface delegates allocation, name lookup, procedure
completion, lifetime tracking and work limits to the executing job. The
writer emits only the union of referenced byte intervals.

ColorImageDecoder receives bounded byte suppliers, a transform and a work
counter. It tests color keys before scaling samples. GlyphVariations operates
on sfnt tables without interpreter or AWT dependencies. The optional JVM
InkPlateRenderer consumes the same immutable pages as PDF and SVG. Page
sides are part of the page snapshot, while PDF enforces document-wide
consistency. These components can be tested independently of operator dispatch.

BinaryArrayLayout assigns shared cells after object discovery and relocates
references before serialization. It never follows Java list equality through
cyclic graphs. BinaryObjectReader checks the reachable record and
string ranges before constructing shared views. Its array backing store
excludes the string payload. ExplicitImageMask keeps interleaved rows packed
until the corresponding color samples are available. For both independent
and row-interleaved sources it validates the common footprint, expands
samples onto a bounded common grid and scales the image transform once.
The plate renderer delegates process channel extraction to RasterImage so
it can reuse clipping, interpolation and compositing in the Java2D adapter. VariationStore evaluates the per-instance
region weights once, then selects the metric row by glyph ID. The interpreter
retains access checks and delegates all three formats to portable code.

VariationStore supplies CFF2 blend weights and OpenType advance deltas.
PsArray views share a revision counter. Writes and undo operations increment
that counter so the next procedure invocation refreshes cached instructions.
Running frames retain their own revision and switch to live cell reads on
a mismatch. This avoids recompiling a long procedure on every self-write.
The VM owns access and save lifetimes. VirtualFileSystem exposes copies of
host output while the interpreter works with its synchronized store.
ColorAdaptation isolates the PQR matrix and reference points from the
interpreter. Only the transform calculator can read its reference arrays.

HostFontMap provides job-local glyph caches for explicitly supplied fonts.
The shared UnicodeCmap handles the Unicode mapping separately from portable outline decoding.
The worker and main-thread wrappers pass font bytes as a length-delimited
argument separate from the PostScript source. They share the same bounds
and do not modify currentfile offsets or add font bytes to the document.


PageDevice is an immutable part of each graphics checkpoint. It owns the
media dimensions, copy policy, physical offset, rotation and duplex settings.
The interpreter validates dictionary entries before installing a new device.
GraphicsState resets the transform and clipping only on a geometry change
or when returning from the null device. SubsVector handles unsigned Type 0
range decoding separately from font selection and matrix composition.

PackedArray exposes a read-only PsArray interval. An executable packed view
shares the same cells and revision while retaining its packed attribute.
BinaryObjectWriter groups repeated name bytes separately from string slices
so a mutable string never shares storage with a name.

Type1FontProgram passes a snapshot of named glyph programs to Type1Outline.
Component decoders share the remaining byte budget and have no component
lookup table, which bounds composite depth. PdfStencil packs the coverage
bits for ordinary PDF. PdfRenderer uses the same native color resources for
paths and stencils. The archive renderer keeps the resolved RGB path.

## Browser and JVM execution

Both TeaVM targets (JavaScript and Wasm GC) enter the Java interpreter via
[BrowserApi](src/browser/java/io/github/carstenartur/postscript/browser/BrowserApi.java).
The handwritten [JavaScript API](browser/index.js) loads the generated module.
Keep operator semantics and font selection in portable Java. The platform
supplies services such as font outlines, so identical execution logic alone
cannot guarantee identical pixels. Shared programs and graphic probes in
src/browser/test exercise all three runtimes.

The interpreter owns job state. During composite text traversal it selects a
descendant temporarily and restores the current and root fonts together.
GlyphPath collects Type 3 path marks independently of the output renderer.

Type3GlyphCache owns the per-job stencil index, transformed size estimates
and storage limits. The interpreter reads PostScript operands and applies the
writing-mode origin. A cache entry contains only the mask and advance.
GraphicsState supplies the current color and clip on each replay.

FontManager owns the local and global directories, font validation,
registration, derivation and the selected current/root pair. FontCacheParameters
keeps cache admission policy separate from cached glyphs. Both belong to one
Interpreter.State. The state supplies VM allocation, undo, dictionary access,
operand stack and execution budget. No public API exposes those internals.

TextOperators handles the show family, callbacks, measurement, charpath,
composite traversal and glyph builders. It uses FontManager for selection
and registration state. It calls the job state for PostScript procedure
execution, graphics and access checks. The graphics paint entry points
offer paths to the active charpath collector before painting.

GlyphBudget accounts for outlines and masks across font formats. Its
counters are the source for cachestatus and CurFontCache. All of these
classes are portable Java and are instantiated per job.

FontSetLoader reads bounded binary blocks and resolves a named master
through the same job-local and global resource directories as findresource.
FontSetFaces builds the dictionaries before publication. CffOutline and
ChameleonFont implement FontSetProgram and share the indexed glyph cache.
The optional [Chameleon reader](conformance/chameleon.md) is supplied by
the Java host. PostScript code cannot select or install a reader.

CMapOperators owns the job's CIDInit and BitmapFontInit state,
CMap construction, composition and CID selection. CMapIndex indexes immutable
mappings and handles invalid byte sequences. The ordinary composite decoder
in TextOperators receives only replacement bytes for nested mappings.

ResourceManager owns the local and global resource directories for each job.
It looks up category methods, enumerates keys and shares the Encoding search
with findencoding. FontManager supplies the live font directories and
CMapOperators installs streamed font resources through the same registry.
The interpreter provides VM write barriers and procedure execution to all
three components on the JVM and both TeaVM targets.

StreamOperators owns each job's stream registry, filter construction,
file operators, cursor aliases and cleanup. The VM calls it to check active
callbacks before restore and to reclaim streams. Decoders and encoders
continue to share the interpreter's execution and storage budgets.

ImageOperators handles image, imagemask and colorimage, including source
validation, component ordering and placement. TextOperators reuses the same
stencil painter. ColorImageDecoder handles alternate color spaces and masks.
ImageSamples unpacks component bits. Sampled functions use exact-length
reads independently of the short-image policy. JVM, JS and Wasm GC share
these Java classes.

ColorOperators owns color space selection, conversions, transfer curves,
tint transforms and color rendering for one job. GraphicsState stores the
selected components and immutable transfer tables across save boundaries.
Explicit profiles execute procedure callbacks on the same operand and
execution stacks as other operators. ColorAdaptation handles the PQR math.

PatternOperators manages local pattern instances, tile placement and nested
painting. GraphicsState captures tile attributes without retaining the
construction path or clip. ShadingOperators validates dictionaries and
builds continuous, mesh and patch drawings. For axial and radial gradients
in non-device spaces it calls ColorOperators during interpretation and stores
sampled alternate components. No renderer needs a live interpreter for replay.

HalftoneOperators handles screen and overprint operators. GraphicsState stores
the installation form alongside immutable threshold data. InkPlateRenderer
selects a named threshold at render time and PdfRenderer uses the common
fallback threshold for composite output.

GraphicsStateOperators manages graphics state objects and clipping. Each
object has a shared cell for access views, with snapshot replacement and
local VM undo. GraphicsState owns geometry and graphics frames. The
interpreter coordinates VM save boundaries and page device callbacks.

### User paths

`UserPathOperators` owns the per-job cache, encoded path reader, stroke
outlines and hit testing. It shares number decoding with text and rectangles.
Text outlines use the same stroke geometry. JVM and browser targets dispatch
through the same Java implementation.

### VM boundaries

`VmOperators` coordinates per-job save tokens, VM parameter operators,
restore validation and the graphics boundary shared with grestore and
cliprestore. The execution loop records pending procedure cells independently
of debugger frames. `VmUndoLog` and `VmObjectLifetime` retain responsibility
for undoing mutations and tracking allocation epochs.

### User objects and binary sequences

`ObjectOperators` owns user object lookup, job-local binary names, token
decoding and structured output. `BinaryObjectReader` and `BinaryObjectWriter`
handle record layout. Stream permissions and file ownership remain with
`StreamOperators`. The interpreter dispatches the same Java code for all targets.

### Interpreter parameters

`ParameterOperators` builds snapshots and validates updates for user,
system and virtual device parameters. It applies changes to the existing
job state after validation. VM save boundaries, font cache accounting and
file permissions remain with their respective owners.

### File and stream operations

`FileOperators` implements the operand contracts and delegates file ownership,
cursor sharing, filter construction and execution to `StreamOperators`.
`VirtualFileSystem.scratch` creates a bounded in-memory capability for a
single job. The low-level browser export `renderSvgWithScratch` opts into
that capability. Existing rendering entry points keep their file policy.

### Page lifecycle

`PageOperators` validates page requests, owns activation counts and runs
Install, BeginPage, EndPage and policy callbacks. Graphics and VM restores
delegate device transitions to this same controller. Immutable `PageDevice`
values include margins and the declared imaging box. `GraphicsState`
converts device margins to points when constructing the default matrix.

`ExecutionOperators` binds live procedure cells through the VM mutation
layer and shares destination validation between dictstack and execstack.
`ComparisonOperators` handles object equality, byte ordering and logical
operations in the shared Java core.

`PathOperators` interprets path operands and dispatches enumeration callbacks.
`GraphicsState` owns the current path, `PathOperations` handles geometry and
the user-path component supplies the same stroke boundary for both path types.
`FormOperator` validates live form entries and scopes painting to a graphics
checkpoint. Only the private Implementation entry bypasses the normal write
access check. Dictionary capacity and VM undo use the normal mutation path.

`ParameterOperators` installs the per-job status dictionary and global
identity strings before profile filtering. It owns the system clocks and
reports device capabilities from the virtual file store's immutable grants.

`DiagnosticOperators` centralizes plain and detailed output, stack
inspection, echo control and prompt dispatch. It shares scalar conversion
with cvs and sends bytes through the existing bounded virtual stream.

`JobOperators` owns the standalone job boundary and virtual executive.
`Lexer.Cursor` detects statement boundaries with the same token rules as
ordinary execution. A cursor tracks its own file validity so the job can
release completed statements while retained file aliases stay closed.

`SeparationOperators` owns the Trapping ProcSet and routes overprint state
to the graphics context. `GraphicsModel.Ink` resolves individual plate
coverage, including sampled CMYK exceptions. Immutable page zones carry
no interpreter references. Device installation captures default zones.
The JVM `ProcessTrapping` stage operates on continuous-tone process plates,
leaving the shared display list and composite preview unchanged.

### Character selection

`EncodingVectors` owns the two built-in arrays per interpreter. Language
profiles control lookup in systemdict. Internal font construction can still
use the vectors when a name is hidden. ISO derives its own storage from
the common Standard range. Only the host outline adapter (`HostGlyphs`)
translates these glyph names to Unicode.

### Embedded programs

`FontPrograms` owns the temporary eexec input and the per-job Type 1 and
sfnt caches. The stream layer handles source access and closure. Execution
uses the ordinary scanner and a loop-exit boundary. Type 1 programs are
keyed by font dictionary identity because a shared CharStrings dictionary
can invoke distinct local subroutines. The graphics state and VM notify the
same cache owner when a checkpoint or dependent dictionary changes.

### Name operands

`NameOperands` handles literal and executable names used as data by
dictionary entries, resource categories and rendering procedures. Only
the text conversion also permits readable strings. Neither operation
executes a name or resolves it through the dictionary stack.

### Composite outlines

Type 1 seac and legacy Type 2 accented endchar share `GlyphComponents`
for geometry placement. Each decoder owns its sidebearing rules, component
selection and execution limits. A Type 2 child gets fresh operand and hint
state and spends the parent's remaining instruction budget. Component
selection uses a per-face index restricted to StandardEncoding names.
