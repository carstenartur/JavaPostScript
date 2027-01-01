# PostScript Levels 1–3 conformance

This document describes the working tree. Published alpha packages can have
different capabilities. The reference is Adobe's [PostScript Language Reference,
third edition (1999)](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf).
See the [implementation provenance](../CLEANROOM.md) for the separation between
specification-based implementation and external comparisons.

The DOS EPS envelope follows Adobe's [Encapsulated PostScript File Format
Specification 3.0](https://printtechnologies.org/standards/files/epsf_spec_v3_0.pdf#page=23),
section 5.2, table 1. The reader validates little-endian offsets, lengths,
exclusive TIFF or WMF sections and the optional XOR checksum. Support for
the envelope is independent of operators and data blocks in the program.
The [external checks](../integration/eps/README.md) exercise public documents.
The [WasmTex comparison](../benchmarks/eps-interop/README.md) uses the binary
package as an external comparator only.

The [implementation inventory](conformance.tsv) includes constants and
delimiters. The JVM inventory test checks both tables against the registry
and language-level data.

| Registered names | Partial | Unverified | Verified |
| ---: | ---: | ---: | ---: |
| 376 | 5 | 0 | 371 |

Each verified registry entry has a [review](../conformance/reviews.tsv)
for every applicable profile. These are project assessments within the
documented implementation limits. The inventory also supports `missing`.
Verification requires documented specification semantics, operand variants,
error conditions, boundary cases and differential tests where applicable.
The inventory test prevents registered names from silently escaping tracking.
The [version 1.0 matrix and shared programs](../conformance/README.md)
track level-specific requirements and test results separately.

Full Level 3 claims require an independently reviewed complete reference inventory,
language and graphics semantics, font/image/filter support, resource and VM
behavior, and representative real-document comparisons. Performance claims require
equivalent output and controlled comparisons, not smoke measurements.

## Language-level inventory

Run `python3 scripts/audit-plrm.py` or add `--tsv` for one row per binding.
The [level table](language-levels.tsv) joins the [project index](plrm-8.1.txt)
to PLRM §8.1 and Appendix A. A name is grouped by its base level. Later
operand forms and changes in behavior require separate tests.

| Base level in §8.1 | Names | Partial | Unverified | Verified | Dictionary entries |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 | 228 | 0 | 0 | 225 | 3 |
| 2 | 108 | 0 | 0 | 106 | 2 |
| 3 | 7 | 0 | 0 | 7 | 0 |

`ConformanceInventoryTest` checks lookup of all 343 names in compiled and
streaming jobs after initializing UserObjects. The audit separately tracks
five Level 2 aliases, eexec and five other registrations without a level assignment.
Passing lookup alone gives no percentage of language conformance.

Table A.1 adds 33 bindings in procedure sets. The JVM test resolves all 33
executables in their own dictionaries. The same spelling can identify
different procedures, in particular StartData.

| Procedure set | Available names | Known gaps |
| --- | ---: | --- |
| CIDInit | 23 of 23 | Modal escape and shift fonts cannot be CMap targets |
| ColorRendering | 3 of 3 | Device-specific selection and color conversion remain limited |
| BitmapFontInit | 3 of 3 | One-bit masks with integer extents and bounded job-local cache |
| FontSetInit | 1 of 1 | Binary CFF1. [Type 14](../conformance/chameleon.md) requires an external reader |
| Trapping | 3 of 3 | Continuous-tone CMYK vector plates only |

### Tested language behavior

- **Dictionaries** (§§3.3.9, 3.4 and 8.2). Explicit profiles use the
  first pair when a dictionary literal repeats a key. Compatibility
  mode keeps the last pair. Composite keys use shared storage identity.
  Level 1 fixes the capacity of dictionaries created with `dict`.
  Levels 2 and 3 permit growth within the logical VM budget.
  See the [dictionary review](../conformance/dictionaries-access.md).
- **Access attributes** (§§3.3.2 and 8.2). For arrays, procedures,
  strings and files, readonly, executeonly and noaccess restrict the returned
  reference. Other references keep their rights and share the same data.
  Dictionaries share their access state. A read-only dictionary
  rejects `noaccess`. Output-only files reject `executeonly`.
  Executable conversion preserves restrictions.
  An executable file can run with read access disabled.
- **Numbers and control flow** (PLRM §§3.2, 8.2). Radix literals in bases
  2 through 36 use all 32 bits. A decimal integer outside the signed range
  can become a real. Out-of-range radix patterns signal limitcheck.
  Malformed string literals signal syntaxerror. The token and conversion
  operators distinguish these errors from hard host limits. A real initial
  value or increment produces real loop indices. Repeat requires an integer.
- **Composite fonts** (§5.11 and Adobe Technical Note 5014). Rearranged
  fonts map code ranges to other fonts. Each descendant can have its own
  transformation. A nested FMapType 9 destination accepts one to four bytes
  with a depth limit of 16. BitmapFontInit adds and removes one-bit CIDFont
  type 4 glyphs with horizontal or vertical metrics. Each cache entry costs
  128 logical bytes plus its row-padded bitmap. Existing pages retain their
  masks when the job removes glyphs.
- **Font sets** (§5.8.1 and Adobe Technical Notes 5176 and 5177).
  FontSetInit StartData reads a binary CFF1 stream with up to 16 faces and
  65,535 glyphs in total. Tests check widths, outlines, re-encoding, lookup
  and restore. [CID-keyed CFF1](../conformance/font-traversal.md) supports
  horizontal widths, sparse CID charsets and FDSelect 0 and 3.
  [Predefined CFF1 charsets](../conformance/font-interactions.md) include
  ISOAdobe, Expert and ExpertSubset. ExpertEncoding is selected by a
  separate Top DICT operand. Name-keyed CFF1 font sets support legacy
  accented endchar and dotsection. Synthetic CFF font sets, stroked
  outlines and the virtual font set file system remain outside this path.
  A host can supply a Java reader for [Chameleon](../conformance/chameleon.md)
  master and descriptor data for Type 14. No stock Adobe binary decoder is
  included. The CIDInit procedure of the same name reads CIDFont data.
- [Trapping and overprint](../conformance/separations.md) (§§4.8.5, 6.3).
  Pages retain ordered zone paths and resolved plate parameters. The JVM
  plate preview spreads process inks on continuous-tone CMYK vector pages.
  No device advertises full TrappingType 1001. PDF and composite renderers
  do not apply this plate preview.
- **Filters** (§3.13). Writable strings, procedures, chained filters and
  authorized files can receive NullEncode, ASCIIHexEncode, ASCII85Encode,
  RunLengthEncode, LZWEncode, FlateEncode, CCITTFaxEncode and DCTEncode.
  Tests cover packet boundaries, termination, flushing, CloseTarget and
  errors. A callback cannot restore past its active filter. See the
  [filter options and limits](USER_GUIDE.md#bounded-file-input-and-image-decoding).
  The LZW decoder accepts 3–8 bit units and either code bit order at Level 3.
  The encoder uses 8-bit units and high bits first. Level 2 excludes PNG
  prediction and Flate. Complete predictor rows are required on close.
  Explicit levels ignore row parameters when prediction is disabled.
- **[Paths](../conformance/path-construction.md)** (§§4.4, 4.6, 8.2).
  Pathbbox projects the device rectangle back into user space and returns
  four reals. When a path already contains a drawn segment, Level 1 includes
  a final unused moveto in the bounds. Levels 2 and 3 omit it. Setbbox constrains
  subsequent coordinates, including curve control points. [User paths](../conformance/user-paths.md) check
  their header and round the translation during construction.
- **Pages** (§8.2, copypage). Compatibility mode retains marks as in
  Levels 1 and 2. `vm.withCopyPageMode(Interpreter.CopyPageMode.ERASE_LEVEL_3)`
  returns a Java interpreter that erases marks after all copies. Both keep
  the graphics state. This option selects only copypage behavior.
- **Color rendering** (§7.1.3). Findcolorrendering calls the ColorRendering
  procedure set for the device and halftone names. A matching resource
  returns its name and true. Otherwise the substitute procedure receives
  the original intent and its result is paired with false. The default
  substitute is DefaultColorRendering. Programs can define a replacement
  procedure set.

### Independent checks and known differences

The tests use project-authored programs and generated byte patterns.
`ExtendedDifferentialIT` compares 24 added predicates with an external
Ghostscript process. The browser probes render a mark only on success and
check both foreground and background pixels in JavaScript and Wasm GC.
No interpreter source, prologues, third-party documents or fonts are needed
for these probes.

Local black-box comparisons used Ghostscript 10.05.1. The native build has
wider integers than this interpreter. Its path bounds can differ around
declared rectangles and fractional user-path translations. On implicit
restore of an encoder with an older string target, JavaPostScript writes the
end marker while the reference left the target unchanged. Explicit close
is tested separately. The JVM tests keep these cases distinct from the
shared differential predicates.

## Current tested extensions

- [DCTDecode](../conformance/filter-parameters.md) uses a host codec.
  The portable implementation accepts one to four components for 8-bit
  baseline JPEG. Separate or interleaved pairs are returned as raw samples.
  CMYK and YCCK Adobe APP14 cases are differentially tested. Twelve-bit JPEG
  and progressive two-component input are unsupported. An independent portable
  decoder supports 8-bit sequential/interleaved and progressive Huffman scans,
  including DC/AC first and refinement passes, EOB runs and restart parsing.
  Baseline and progressive Gray/RGB were compared with the JDK decoder;
  baseline CMYK/YCCK, progressive RGB/CMYK with restart markers, and progressive
  YCCK were also compared independently. Arithmetic coding and lossless JPEG
  are unsupported; chroma interpolation and IDCT rounding can differ.
- Flate/LZW prediction: TIFF Predictor 2 and PNG Predictors 10–15, with
  supported packed samples and bounded row state. The shared
  [parameter checks](../conformance/filter-parameters.md) cover invalid
  selectors, incomplete rows and seekable snapshots.
- Path flattening and reversal still need further differential cases.
  Arc controls use a cubic approximation. [Page copies](../conformance/page-devices.md)
  preserve graphics parameters. Explicit Level 3 clears marks, Levels 1
  and 2 retain them. [Graphics restoration](../conformance/graphics-state.md)
  covers nested frames and VM saves. Level 1 protects charpath outlines from path enumeration.
  In Levels 2 and 3 the host can flag fonts through
  `FontMetricsProvider.protectedOutlines` (default false).
- [Font registration](../conformance/font-registration.md) checks dictionary structure,
  handles local and global resource bindings and exposes findfont as a procedure.
- [Font cache parameters](../conformance/font-parameters.md) share user thresholds with MaxFontItem and MinFontCompress.
- [Font derivation](../conformance/font-derivation.md) tracks the original font,
  composes scale matrices and resolves selectfont misses via findfont.
- [Text measurement and positioning](../conformance/text-positioning.md)
  includes numeric arrays and encoded number strings for xshow, yshow
  and xyshow. [Kerning and character mapping](../conformance/text-callbacks.md)
  cover kshow and cshow for supported font mappings.
  [Glyph selection and outlines](../conformance/glyph-paths.md) covers rootfont, glyphshow and Type 3 charpath. Charpath also supports filled Type 1 / host
  outlines including supported nested composite mappings.
  The [font program review](../conformance/font-builders.md) covers stroked Type 1
  outlines and up to eight nested Type 3 builders. Named Type 1 seac components use
  StandardEncoding and share the charstring execution budget. [Type 3 cache devices](../conformance/glyph-cache.md) restrict color changes and images while allowing masks. Setcachedevice2 supports WMode 1
  advance and vertical origin displacement.
- PDF 1.4 is an output adapter, not a PostScript operator or PDF interpreter.
  It emits path outlines, native CMYK and device-RGB raster images and masks, and native
  Gray/RGB/CMYK Types 1–7 shadings (Type 5 converted to Type 4). Explicit
  host CMYK ICC profiles are embedded for native shadings; a custom conversion
  without profile bytes uses a bounded raster. No embedded fonts, PDF/X, general
  separation preservation or automatic page-device support.

## Extended operators and limits

- [Named resources](../conformance/resource-management.md) support global category
  dictionaries, InstanceType checks, custom methods, non-name keys and
  local encoding overrides. Lookup, status and enumeration cover implicit filter,
  color-space and numbered type categories. Codec availability follows the
  configured host. Named enumeration reuses the supplied scratch string.
  Local entries can shadow global entries. Global mode restricts lookup
  and switches [FontDirectory](../conformance/font-directory.md).
  The read-only local view includes unshadowed global fonts. Font
  resources share the font operators.
  External lookup, all resource categories and complete directory semantics
  remain outside the supported subset.
- [Control flow](../conformance/control-flow.md) respects dynamic loop scope.
  An `exit` across `run` or `stopped` raises invalidexit. In an explicit
  level, an uncaught `stop` or top-level `exit` ends only the current job.
  The compatibility profile retains its invalidexit exception.
  Level 3 bind can substitute a visible IdiomSet procedure when the
  IdiomRecognition user parameter is enabled.
- `stopped` catches explicit `stop` and supported language errors. A custom
  handler can recover a nested error or delegate to the saved default.
  The default handler records local stack snapshots. Levels 2 and 3 allow
  disabling them via `$error /recordstacks` and report offending parameters
  for supported parameter dictionaries via `errorinfo`. Overflow at a
  recoverable job-selected operand limit preserves the previous stack as
  an array. Dictionary stack overflow saves the prior dictionary stack
  and returns to the permanent dictionaries before invoking the handler.
  Hard interpreter limits remain in force. The execution stack
  [tracks](../conformance/runtime-boundaries.md) active procedures, executable
  files and executable strings. Complete continuations and printer-specific
  errors remain open. Explicit `handleerror` can report text or binary to
  host-authorized virtual stdout. The host controls job termination.
- [VM status](../conformance/vm-management.md) reports bounded logical allocations
  for the selected local or global space. It does not report JVM heap usage or full
  PostScript GC accounting. The job-local Park–Miller generator retains
  its state across restore. The packing, global allocation and binary format
  modes revert to their saved values. Restore also reinstates user stack
  and memory limits, VM thresholds, reclamation mode, JobName, the user
  path item limit and glyph cache thresholds. Packed arrays preserve shared read-only storage and type
  under cvx, cvlit and getinterval.
- [System identity and clocks](../conformance/system-identity.md) describe the job-local status dictionary and millisecond clock policy.
- [Diagnostic output](../conformance/diagnostic-output.md) uses only authorized virtual stdout. Printing a stack preserves its operands.
- [Virtual named files](../conformance/file-operators.md) support reading, writing, appending and updating
  within the [host policy](USER_GUIDE.md#virtual-files). File attributes
  belong to each reference. Aliases share position, close state and VM
  lifetime. Executable filters and named files can supply `currentfile`.
  With no active file, `currentfile` yields an invalid literal file.
  A string executes in the context of its enclosing file. Use streaming
  execution for inline data. Full filter positioning, standard devices,
  external resources and concurrent update semantics remain open.
- The [virtual page device](../conformance/page-devices.md) supports
  PageDeviceName, PageSize, PageOffset, Margins, ImagingBBox, HWResolution,
  NumCopies with #copies fallback, Duplex, Tumble and Orientation (0–3).
  See [page procedures](USER_GUIDE.md#duplex-and-vector-plates) for
  Install, BeginPage, EndPage, suppressed pages, reactivation and the
  different copypage behavior at Levels 2 and 3. A null device suspends
  callbacks. The currentpagedevice dictionary is read-only. Policies can
  reject, ignore and report unsupported requests. The Level 3 OutputDevice
  resource lists the virtual page-size range and the host resolution.
  [Complete print jobs](USER_GUIDE.md#bounded-file-input-and-image-decoding)
  deactivate the page device at normal EOF. Preview APIs preserve unfinished
  marks. The host has no physical stock, trays or operator panel.
- [Forms and path conversion](../conformance/path-forms.md) share the same Java implementation across targets. Type 1 forms run without a cache.
- Clippath uses an
  optional Java2D intersection provider and a portable bounded polygon
  arrangement supporting concave/self-intersecting paths, multiple contours,
  nonzero/even-odd winding and holes; curves are flattened at 0.05 page points.
  Strokepath builds the boundary of the stroke union using either provider.
  Portable stroke expansion supports miter/round/bevel joins,
  butt/round/square caps and dash patterns, with curve/round approximations.
  Hairline strokepath uses a nominal 1-point device width; normal SVG strokes
  use a one-pixel non-scaling stroke, Java2D uses its zero-width device stroke.
- [Graphics state objects](../conformance/graphics-snapshots.md) capture the current and root
  fonts, clip stack and path. Global destinations reject local references.
  The null device has an identity default matrix and a point clip.
- Colored/uncolored tiling-pattern fills, binary pattern image masks and
  pattern strokes with desktop or portable stroke providers.
  [Pattern and shading reviews](../conformance/patterns-shading.md) cover creation-time state,
  clipping of shading backgrounds and bounded alternate-color sampling for
  gradients, surfaces, meshes and patches in supported CIE, Separation and
  DeviceN spaces.
  Gray/RGB/CMYK Type 1 function-based, Type 2 axial, Type 3 radial, Type 4/5
  triangle meshes and Type 6/7 Coons/tensor patches use native PDF shadings.
  Java2D/SVG use bounded analytic function/triangle rasterization and bounded
  patch tessellation with shared edge steps. Type 5 becomes native Type 4.
  FunctionTypes 0 (one- and two-dimensional linear or cubic sampling), 2, 3 and
  bounded 4 calculators (restricted arithmetic/stack/conditional operators)
  and arrays of scalar functions are implemented. Mesh sources can be arrays,
  byte strings or bounded file streams with packed fields.
  CMYK native PDF uses DeviceCMYK or explicitly supplied ICCBased color;
  portable display conversion without profile uses the core CMYK approximation.
  Folded/degenerate patches, exact raster tessellation, broader function variants,
  and exact stroke-adjustment and hairline outline semantics remain open.
- Composite Type 0 FMapTypes 2, 4, 5 and 6 including nesting. SubsVector
  accepts one to four bytes per code with a byte-sized residual for the descendant.
  Root FMapTypes 3, 7 and 8 select descendants by escape, double escape
  and shift codes. A Type 3 mapping can nest under mapping 3 or 7.
  Fixed or modal mappings may lead to a CMap at Level 3.
  [Font interactions](../conformance/font-interactions.md) covers writing
  modes and selector changes. Other features include Type 42 embedded glyf-based TrueType
  (portable unhinted outlines and desktop host provider),
  filled charpath, and vertical Type 3 cache-device metrics. An explicit
  implementation extension selects a bounded TTC face with /FontIndex and
  accepts OpenType CFF1 outlines (unhinted Type 2, local/global subroutines,
  CID-keyed CFF FDSelect 0/3 parsing). Full PostScript CID resource/CMap
  composition (beyond the bounded CID implementations described
  below), CFF2 hint variation, OpenType CFF1 composite endchar,
  nonstandard CFF FontMatrix, stroked glyph paths, advanced variation metrics, sfnt
  padding variants, and full font-cache/device semantics remain open.
- Radix notation supports bases 2–36. Values share the double numeric model
  and large integers can lose precision. Invalid digits yield a name during
  scanning. Numeric string conversion requires a leading numeric token.
- Global procedures and their nested literals respect allocation mode.
  Local composite references are rejected on writes to global procedures.
- Uncolored tiling patterns retain their Gray, RGB or CMYK components
  for currentcolor and tile painting. CMYK can retain native overprint.
- Binary and ASCII hex eexec support currentfile, string, filter and
  virtual file sources. The initial system dictionary rejects direct
  definition with invalidaccess. Explicit userdict writes persist.
  The host reinstates the caller's dictionary stack on exit. Nested
  eexec and PFB container unpacking remain unsupported.
- [Image operators](../conformance/image-operators.md) repeat string data in explicit
  Levels 2 and 3. Empty callbacks and EOF retain completed rows. Level 1
  requires procedures. The compatibility profile retains the 16-bit
  extension for ordinary and planar samples and
  supported custom spaces. ImageType 4 MaskColor is limited to 12 bits.
  Managed 12- and 16-bit CMYK converts before rounding. Packed planar
  sources discard padding on each row. The page model stores 8-bit channels.
- Literal strings materialize as independent mutable execution objects, with
  executable shared views for executable search targets and getinterval.
  String writes persist across restore on surviving storage. Local
  references and new allocations still obey restore boundaries. The
  public top-level execution result represents strings as Java
  String values. Diagnostic output, user objects, isolated quit, and controlled
  job entry are supported; privileged startjob always returns false.
- Explicit graphics-state objects, clip save/restore, bbox declarations, user
  paths in ordinary and bounded encoded forms, point/region hit testing, and
  FormType 1 painting are supported. Curves, stroke outlines, hit testing and
  bounding geometry inherit approximation limits; bounded user-path caching retains normalized paths; form caching
  is not implemented. Smoothness and stroke-adjust flags are recorded, not full
  device rasterization algorithms. Null device suppresses marking.
- [Interpreter parameters](../conformance/interpreter-parameters.md) expose
  job-local user settings, cache controls and virtual device properties.
  Languagelevel reports the selected dialect. User and real time are
  job-relative approximations. The host controls VM, file access and job
  isolation. Printer administration and physical device settings are outside
  this profile.
- Transfer/black generation/undercolor removal procedures are sampled on a bounded
  grid. Explicit profiles use the job interpreter for callbacks. The compatibility
  profile retains the calculator evaluator. Transfer affects contone path,
  image and shading output. Screen, halftone and color-rendering descriptors are
  retained; physical halftone screening and general CRD execution are not
  reproduced.
- Indexed palettes accept device and supported CIE bases. Level 3 also
  accepts Separation and DeviceN bases. Lookup procedures can supply signed
  CIE values. Lookup strings always scale bytes to the unit interval.
  Separation and DeviceN can use CIE alternatives. In explicit profiles,
  [color transformations](../conformance/color-transformations.md) can resolve
  user procedures. In compatibility mode, tint transforms and
  CIE decode procedures use a bounded calculator. Supported paths include
  CIEBasedA/ABC matrices and CIEBasedDEF/DEFG table interpolation for
  vectors, bounded ImageType 1, coextensive Type 3 and Type 4 images.
  Matching white and black points bypass adaptation. Changing the rendering
  dictionary remaps the current CIE color.
- Explicit profiles derive device queries from the logical color space.
  When it has no device equivalent, the queries return zero components.
  CMYK to gray adds the black component before clipping (PLRM §7.2).
  Compatibility mode retains its preview-based queries. PDF can preserve
  native vector spot names and tint functions with supported device
  alternatives. CIE alternatives and custom-space images use RGB output.
  Native spot planes for those cases and arbitrary decode procedures
  remain open.
  Device CMYK overprint is retained for unprofiled native PDF vector marks,
  CMYK images and native painted stencils. One-bit stencils also support
  Separation and DeviceN via the vector tint function resource.
  [InkPlateRenderer](USER_GUIDE.md#duplex-and-vector-plates) supports explicit
  vector colorants, native CMYK rasters, painted stencils and successive
  Type 3 threshold screens on a plate. Separate and row-interleaved ImageType 3 masks
  can use a bounded common grid. Row interleaving requires an integral
  ratio in either direction between mask and data row counts.
- [User objects and binary formats](../conformance/object-sequences.md) share a job-local operator module.
  Format zero disables binary token recognition in streaming input and
  token. Pretokenized programs retain their original token boundaries.
  Binary-object input and output support short and extended-length sequences,
  numeric/name/string/boolean/null/mark/array/procedure records in formats 1–4,
  including nested arrays. Binary scalar tokens, homogeneous numeric arrays and
  standard indexed system names are supported. Compatibility output uses system indices
  for 451 names (indices 0–225 and 256–480). Strict levels write textual names and reject cyclic
  arrays, packed arrays and operators on output. Repeated non-indexed names share a byte range,
  separate from mutable strings. Use tag zero for Ghostscript input. Nonzero
  response tags are accepted by this reader for local round trips.
  For real numbers, native real tokens choose the
  little-endian convention. Job-local user name indices, executable strings and shared or cyclic
  literal arrays are supported. Executable array cycles survive decoding and bind.
  Overlapping string and literal array intervals preserve aliasing on input and output.
  Unreferenced gaps in backing strings are excluded from serialization.
  In compatibility mode bound operators use immediate name lookup at decode time. A redefined name
  at the receiver can still change semantics. Literal and executable views share storage
  across cvx, cvlit, getinterval and binary sequences. A write invalidates
  compiled code for the next invocation. A running frame reads subsequent
  cells directly after a write, including writes through overlapping aliases. Mutable byte strings and their
  intervals are read one byte at a time by forall, including writes to later bytes.
- [CMap and CID](../conformance/cmap-cid.md) tests include byte-wise codespace bounds, invalid-code recovery, procedural CIDFontType 1 and Type 3 forwarding.
- Composefont supports multiple TrueType CIDFontType 2 descendants, Identity-H
  and Identity-V, explicit code spaces, CID char/range and notdef char/range,
  usefont and usecmap. The bfchar and bfrange operators support single-byte
  destinations for Type 1, 3 and 42 fonts and glyph names, including
  arrays of names for ranges. Type 3 glyphshow can also resolve names through Encoding for BuildChar.
  Each entry in a name array counts toward the 10,000-range limit.
  Level 3 accepts at most 100 source entries per mapping block (Adobe TN 5014 §7).
  Multi-byte targets can select nested FMapTypes 2, 4, 5, 6 and 9. TrueType vertical metrics use vhea/vmtx. A bounded
  CIDFontType 0 path accepts GlyphDirectory arrays and dictionaries or direct GlyphData Type 1 charstrings with FDArray
  and CIDMapOffset. Streaming Binary and Hex StartData and Private SubrMap
  offsets are supported. See [CID data handling](CID-PROVENANCE.md)
  for decoding, validation and storage limits. Type 0 honors explicit sbw displacement.
  A font with a single metrics set uses it in either writing mode (PLRM §5.4).
  For embedded glyf fonts, VariationAxes selects a bounded runtime instance.
  See [font limits](USER_GUIDE.md#variable-truetype-fonts) for metric limitations.
  A [preprocessing helper](USER_GUIDE.md#variable-truetype-fonts) pins glyf axes. CIDMap string, array or numeric offset mapping is
  supported for Type 2. A GDBytes entry can span CIDMap strings.
- SubFileDecode supports bounded streaming byte counts and marker-delimited
  input (including repeated markers and overlaps), positional and dictionary
  parameters. Other filter and image special cases remain tracked.
- Portable JS and Wasm GC output shares the core and SVG model. Actual Chromium
  tests cover JavaScript/Wasm/worker, canvas pixels, binary input, TrueType,
  function and mesh shading, clip holes, strokepath, pattern strokes, and
  baseline/progressive JPEG, CFF/TTC, CMYK, Coons/tensor meshes, hairlines
  and page orientation. Extended user-path, graphics-state, transfer and CID
  rendering are included in the Chromium regression suite, including vertical
  CID metrics, Separation marks, binary numeric tokens, and Indexed images. Optional sampled CMYK
  tables approximate a host transform. Desktop standard-font metrics, full ICC color
  management and full curve/stroke precision remain open for the portable
  browser entry point. Browser worker termination is recommended for
  untrusted jobs.

The inventory is not exhaustive. Do not equate name coverage with Adobe
Level 3 compliance.

## Additional implementation boundaries

- [Glyph cache usage](../conformance/cache-status.md) includes native and embedded outlines, CID bitmaps and Type 3 masks in logical bytes. Limits
  and reclaim invalidate caches. They do not measure JVM heap usage.
- [Screen and overprint operators](../conformance/halftones.md) support halftone types 1–5
  and Level 3 file-backed types 6, 10 and 16. The virtual raster device
  can fit high-precision screens and defer spot sampling until painting.
  Type 3 thresholds become PDF Type 6. Type 4 and all-threshold Type 5
  screens retain individual plate thresholds in InkPlateRenderer.
  Composite PDF uses the gray or default threshold for all components.
  Physical output depends on the viewer and printer. The preview stays contone.
- ImageType 3 supports independent bilinear sampling of mask and color
  within the image budget. Ghostscript can retain a hard edge at 72 dpi.
  Interpolate requests reach Java2D, SVG and PDF. ReusableStreamDecode
  provides [bounded seekable input](../conformance/stream-filters.md) with
  Filter, matching DecodeParms, AsyncRead, Intent and CloseSource.
  Chains may use the supported decoders. Nested reusable streams are rejected.
- Browser tests sample actual pixels for streamed CID subroutines, executable
  strings and interpolated images with both mask sampling policies.

## Execution limits

The [virtual executive](../conformance/job-control.md) reads authorized
%stdin. Explicit profiles prompt per statement, compatibility mode once
per stream. Output requires an authorized %stdout. Start dispatches to
executive. This standalone host has no persistent jobs or terminal editor.

Type 1 color rendering dictionaries support MatrixPQR, TransformPQR,
RangePQR, MatrixLMN, EncodeLMN, MatrixABC, EncodeABC and RGB or CMYK
RenderTable output. TransformPQR uses a bounded calculator with read-only
access to source and destination white and black point arrays. Arbitrary
VM operators are unavailable. CMYK table output converts to the configured
display color space and does not preserve native ink planes.

## Reference and implementation checks

The [independent derivation from the PLRM](../conformance/level12.md)
checks Level 1 and 2 bindings against the published text. The
[source map](../conformance/implementation.tsv) links reviews to classes.
See [how to reproduce the checks](../conformance/README.md#reproduce-the-evidence)
and the [remaining release criteria](../conformance/remaining.md).

## Ghostscript native operator comparison

Run `python3 scripts/audit-reference-operators.py` (optionally `--gs PATH`).
It reports registry status and whether each name is a native operator in the
installed Ghostscript system dictionary. On local Ghostscript 10.05.1, the
non-dot native set contains 344 names. The [classification table](ghostscript-classification.tsv)
records six registered names and 21 other names grouped as implementation,
host/device, display, application or optional operators. Ghostscript also
implements some standard names as procedures. The script flags previously
unseen names. This discovery audit measures neither Adobe language coverage
nor semantic equivalence.

## Runtime comparison with Ghostscript

With JDK 25, Python 3.10+ and Ghostscript on PATH, run from the project root:

```sh
mvn compile
gs --version
python3 scripts/compare-ghostscript.py > target/ghostscript-comparison.tsv
```

This optional local audit runs the same [inventory program](../scripts/resource-inventory.ps)
in two separate processes. It inspects system dictionary types, includes ProcSet
entries and visits every advertised resource category. A dash means that the
name was absent. Resource rows use 1 for present and 0 for absent. The JVM
inventory uses the compatibility profile with Java2D metrics and codecs.
Installed fonts, Ghostscript build options and device configuration affect the
result. Empty categories still appear in the Category rows.

On Ghostscript 10.05.1 with `-dSAFER -dNODISPLAY`, 372 of the 376 project
names appeared in both inventories. JavaPostScript additionally exposed
`defineusername` and three Trapping procedures. Of the 21 additional
non-dot native names in Ghostscript, `internaldict` was a procedure here
and the other 20 were absent. See the [extension classifications](ghostscript-classification.tsv).
The JVM shared all 35 of its standard font names, all 17 filters, all 11
colour space families and four of its five ProcSets with this installation.
Ghostscript also listed DevicePixel and ICCBased. Resource names alone do
not establish behaviour, glyph coverage or an Adobe language level.

The comparison runs all shared Level 3 predicates and the additional
[CID, host and job probes](../conformance/operator-probes.tsv). Run only from a
trusted checkout. Each Ghostscript predicate runs with SAFER, no display,
a private working directory and a ten-second time limit. Use `--jobs N`
to change the default of two concurrent reference processes. The
`--java-only` option checks the project side without invoking Ghostscript.
Both options are local and independent of the product build.

Read the TSV by group:

- `case` gives one result per program. A true value means the program met
  its expectation, which can include catching a specific error. A reference
  exception, timeout, nonzero exit or missing result remains visible.
  A JavaPostScript failure makes the command exit unsuccessfully.
- `dispatch/NAME` links reviewed predicates to actual invocations in the
  streaming JVM using the interpreter's operator counters. A token in a
  comment or an untaken branch cannot provide dispatch evidence.
- `binding/NAME` links the thirteen data bindings to their reviewed type,
  value or identity predicates. These names do not invoke an opcode.
  The command fails if any registered name lacks evidence. An individual
  program can exercise multiple names, so sum only the case rows.
- `operator` and `resource/` rows describe the separate inventory above.

The host grants scratch files to file tests and supplies a finite input
statement to `executive`. The termination probe checks that `quit` prevents
the next operation. The five extensions outside the level inventory run in
the compatibility profile. The shared predicates use explicit Level 3.
Graphics sample fixtures have a separate pixel oracle in the JVM and browser
tests.

### Measured results

With Ghostscript 10.05.1 the JVM passed 3,426 of 3,426 predicates and
Ghostscript passed 3,123. Of the 303 other reference results, 238
returned false and 61 reported a PostScript error. Three calls through
`start` did not reach the result printer. The execution-stack overflow
probe exited with status 255.

- 363 dispatched names and 13 data bindings had linked evidence.
- 292 names matched in every linked case and 79 matched in some cases.
- Five had no common passing linked case. Ghostscript lacked
  `defineusername` and the three Trapping entries. The `start` result
  was unavailable. Five [isolated CID tests](../conformance/cmap-cid.md)
  cover all four previously inconclusive font operations.

### Adobe review of the 316 original differences

The [case ledger](../conformance/ghostscript-review.tsv) retains every
differing Level 3 or compatibility case from [7396387](https://github.com/carstenartur/JavaPostScript/commit/7396387a23cfc0a4d9b0664a8f72f81c12897289).
`before` and `after` are Ghostscript outcomes for the original and revised
programs. A true result means the assertion passed, including expected errors.
Use the case ID to find the program in [programs.tsv](../src/browser/test/programs.tsv)
or [operator-probes.tsv](../conformance/operator-probes.tsv).
The digest covers the reviewed PostScript source in UTF-8 without a line ending.
For 41 original false results the assessment also records the error name
observed by printing a copy of the value just before the predicate compared
it. This diagnostic is separate from the unmodified pass/fail run.

| Decision | Cases | Meaning |
| --- | ---: | --- |
| rule | 101 | Retain the behavior supported by the cited Adobe rule. |
| host | 78 | Initial state, device, resources, stack limits or buffering affect this result. |
| diagnostic | 61 | The test depends on validation timing, error details or side effects. The assessment specifies what is checked. |
| policy | 31 | The host selects a limit, recovery behavior or representation. |
| missing | 26 | This reference lacks the ProcSet or functional rearrangement needed for the test. |
| fixture | 8 | Remove an external dependency or accept both legal representations. |
| fixed | 6 | Change interpreter behavior and the regression program. |
| unobserved | 4 | No Boolean result was obtained. |
| extension | 1 | Compatibility-only binding. |

Thirteen existing cases now pass in both engines. Four corrected Type 0
programs include complete font definitions. Both StartData cases now pass
in Ghostscript. Its incremental array and sparse dictionary cases still
return false. The revised vertical CFF probe checks the actual advance.
The DeviceN probe exercises repeated names in the alternate space.
Seven tests now use a local CMap to compare bitmap or CFF operations.
The upath probe accepts either the executable name or the operator.

The additional limit check covers all seven CMap block kinds and is
independent of the original 316 outcomes. See [CID registration](../conformance/cmap-cid.md).
These classifications concern the stated input and device. An unsupported
feature, an invalid program with competing errors or an absent result cannot
establish complete operator conformance.

Run `python3 scripts/check-ghostscript-review.py` to validate the ledger.
Pass `target/ghostscript-comparison.tsv` as its argument to compare the
complete live inventory of cases with this reference environment. Differences
on other hosts should be reviewed in the context of their device configuration.

The Adobe references use printed pages and sections of the
[PLRM, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf)
and Technical Notes [5012](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5012.Type42_Spec.pdf),
[5014](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5014.CIDFont_Spec.pdf),
[5176](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5176.CFF.pdf)
and [5177](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5177.Type2.pdf).
Operator names refer to §8.2.

### Review of the six initial differences

The normative reference is the [Adobe PostScript Language Reference, third
edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf). The
following page numbers are printed page numbers. All six differences with
Ghostscript 10.05.1 remain visible in the report.

| Predicate | Adobe rule and decision |
| --- | --- |
| `logic.bitshift.sign` | §8.2, p. 539 specifies zero fill. Keep logical right shift. Ghostscript sign-extends −1. |
| `seq.astore.readonly` | §§3.3.2 and 8.2, pp. 37, 535 and 616 restrict writing a read-only target. Adobe gives no special rule for zero elements. We check write access even for an empty target. Ghostscript accepts the empty case. |
| `flag.change.packed-scalar` | §8.2, p. 631 makes the packed container literal and read-only. Its elements retain their attributes. Keep the integer's executable bit. |
| `convert.cvi.binary-short` | §8.2, pp. 566 and 701 requires scanning the string. The incomplete binary token produces syntaxerror. Table 3.16, p. 116 identifies the executing object as the command. Keep cvi. Ghostscript supplies a token description. |
| `convert.cvr.binary-short` | The same rule applies to cvr on p. 567. Both engines report syntaxerror. The command field differs. |
| `convert.cvrs.type` | §8.2, p. 567 requires a numeric first operand. A string gives typecheck here. Ghostscript reports rangecheck even with a valid radix and enough space. |

Two related identity conversions did lose the executable attribute.
The new `convert.cvi.attribute` and `convert.cvr.attribute` predicates
exercise unchanged operands and real type changes on all three levels.
See the [conversion review](../conformance/conversions.md).

References:
- Adobe PostScript Language Reference, third edition, sections 3.14 and 4.8
  (binary encoding and graphics); operator reference in chapter 8.
- Adobe Technical Note 5014, *Adobe CMap and CIDFont Files Specification*.
- Adobe Technical Note 5012, *The Type 42 Font Format Specification*.
