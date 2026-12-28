# PostScript Level 3 conformance

The language reference is the Adobe PostScript Language Reference, third edition (1999).

The DOS EPS envelope follows Adobe's [Encapsulated PostScript File Format
Specification 3.0](https://printtechnologies.org/standards/files/epsf_spec_v3_0.pdf#page=23),
section 5.2, table 1. The reader validates little-endian offsets, lengths,
exclusive TIFF or WMF sections and the optional XOR checksum. Support for
the envelope is independent of operators and data blocks in the program.
The [external checks](../integration/eps/README.md) exercise public documents.
The [WasmTex comparison](../benchmarks/eps-interop/README.md) uses the binary
package as an external comparator only.

The TSV is an implementation and known-missing inventory, NOT an exhaustive Adobe operator
list or a conformance percentage. Registered names include constants and delimiters.
No entry has completed the full verification procedure.

Statuses: missing, partial, implemented-unverified, verified.
Verification requires documented specification semantics, operand variants,
error conditions, boundary cases and differential tests where applicable.
The inventory test prevents registered names from silently escaping tracking.

Full Level 3 claims require an independently reviewed complete reference inventory,
language and graphics semantics, font/image/filter support, resource and VM
behavior, and representative real-document comparisons. Performance claims require
equivalent output and controlled comparisons, not smoke measurements.

## Current tested extensions

- DCTDecode: optional host codec; bounded 8-bit one-/three-/four-component JPEG.
  CMYK and YCCK Adobe APP14 cases are differentially tested. Twelve-bit JPEG
  and full DCT parameter semantics are not supported. An independent portable
  decoder supports 8-bit sequential/interleaved and progressive Huffman scans,
  including DC/AC first and refinement passes, EOB runs and restart parsing.
  Baseline and progressive Gray/RGB were compared with the JDK decoder;
  baseline CMYK/YCCK, progressive RGB/CMYK with restart markers, and progressive
  YCCK were also compared independently. Arithmetic coding and lossless JPEG
  are unsupported; chroma interpolation and IDCT rounding can differ.
- Flate/LZW prediction: TIFF Predictor 2 and PNG Predictors 10–15, with
  supported packed samples and bounded row state. The remaining filter
  parameter and malformed-stream variants require specification review.
- Path iteration, flattening, reversal, tangent arcs and flatness; exact
  degenerate geometry, path normalization and error conditions require more
  differential cases. CopyPage and graphics restoration are partial.
- Spaced/positioned text, kerning callbacks, character callbacks, Type 3
  encoded strings and metrics. Charpath supports filled Type 1 / host
  outlines including supported nested composite mappings. Stroked fonts and
  full cache semantics remain open. Named Type 1 seac components use
  StandardEncoding and share the charstring execution budget. Type 3 setcachedevice2 supports WMode 1
  advance and vertical origin displacement.
- PDF 1.4 is an output adapter, not a PostScript operator or PDF interpreter.
  It emits path outlines, native CMYK and device-RGB raster images and masks, and native
  Gray/RGB/CMYK Types 1–7 shadings (Type 5 converted to Type 4). Explicit
  host CMYK ICC profiles are embedded for native shadings; a custom conversion
  without profile bytes uses a bounded raster. No embedded fonts, PDF/X, general
  separation preservation or automatic page-device support.

## Extended operators and limits

362 operator names are registered (243 partial, 119 implemented-unverified).
The inventory includes eight CMap construction operators. Partial support
includes the following limitations.

- Resource categories use execution-local registration and VM undo, named
  keys, status and glob iteration. Non-Font global registrations survive local
  restore and local entries shadow them; no external resource search, complete
  built-in categories, or global FontDirectory semantics.
- Stop/stopped handles explicit stop and a defined subset of language errors,
  retaining operands at the failing operator and reporting `$error`. Hard
  interpreter limits are not catchable. Explicit custom errordict handlers
  and opt-in operand/dictionary/procedure stack snapshots are supported.
  countexecstack and execstack report active user procedures, not the full
  reference VM continuation stack. Default handler inventory and full semantics remain open.
- VM status reports bounded logical allocations, not JVM heap usage or full
  PostScript GC accounting. The job-local Park–Miller generator retains
  its state across restore. The packing, global allocation and binary format
  modes revert to their saved values. Restore also reinstates user stack
  and memory limits, VM thresholds, reclamation mode, JobName, the user
  path item limit and glyph cache thresholds. Packed arrays preserve shared read-only storage and type
  under cvx, cvlit and getinterval.
- Virtual named read/write/append files, run, readline, token, status and
  flushing are host-allowlisted and memory-bounded. No implicit OS filesystem,
  unrestricted standard device handling, full filter file-position/reset or external
  resource policy. File names, glob enumeration, rename/delete, stdout and hex writes
  use the same host-authorized virtual namespace; input files cannot be changed. Virtual reads and writes support seek/position within the
  current extent (append remains append-only); output is committed
  at explicit flush/close.
- Page device PageSize, PageOffset, NumCopies, Duplex, Tumble and Orientation (0–3), including multi-page PDF using explicit
  device sizes, nullable NumCopies with #copies fallback on showpage and copypage, rotated physical pages and initmatrix, other keys and device
  policies are rejected. Clippath uses an
  optional Java2D intersection provider and a portable bounded polygon
  arrangement supporting concave/self-intersecting paths, multiple contours,
  nonzero/even-odd winding and holes; curves are flattened at 0.05 page points.
  Strokepath builds the boundary of the stroke union using either provider.
  Portable stroke expansion supports miter/round/bevel joins,
  butt/round/square caps and dash patterns, with curve/round approximations.
  Hairline strokepath uses a nominal 1-point device width; normal SVG strokes
  use a one-pixel non-scaling stroke, Java2D uses its zero-width device stroke.
- Colored/uncolored tiling-pattern fills, binary pattern image masks and
  pattern strokes with desktop or portable stroke providers.
  Gray/RGB/CMYK Type 1 function-based, Type 2 axial, Type 3 radial, Type 4/5
  triangle meshes and Type 6/7 Coons/tensor patches use native PDF shadings.
  Java2D/SVG use bounded analytic function/triangle rasterization and bounded
  patch tessellation with shared edge steps. Type 5 becomes native Type 4.
  FunctionTypes 0 (one- and two-dimensional linear sampling), 2, 3 and
  bounded 4 calculators (restricted arithmetic/stack/conditional operators)
  and arrays of scalar functions are implemented. Mesh sources can be arrays,
  byte strings or bounded file streams with packed fields.
  CMYK native PDF uses DeviceCMYK or explicitly supplied ICCBased color;
  portable display conversion without profile uses the core CMYK approximation.
  Folded/degenerate patches, exact raster tessellation, broader function variants,
  and exact stroke-adjustment and hairline outline semantics remain open.
- Composite Type 0 FMapTypes 2, 4, 5 and 6 including nesting. SubsVector
  accepts one to four bytes per code with a byte-sized residual for the descendant.
  Also supported are root FMapTypes 3/8
  (escape/shift state within each string), Type 42 embedded glyf-based TrueType
  (portable unhinted outlines and desktop host provider),
  filled charpath, and vertical Type 3 cache-device metrics. An explicit
  implementation extension selects a bounded TTC face with /FontIndex and
  accepts OpenType CFF1 outlines (unhinted Type 2, local/global subroutines,
  CID-keyed CFF FDSelect 0/3 parsing). Full PostScript CID resource/CMap
  composition (beyond the bounded CID implementations described
  below), nested stateful mappings, other FMapTypes, CFF2 hint variation and CFF1 composite endchar,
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
- The 16-bit image extension covers ordinary and planar samples and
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
- Cache, VM, user, system and device parameter operators expose bounded logical
  subsets, not real PostScript VM/GC, job control, printer devices or cache eviction
  policy. Languagelevel reports the intended Level 3 dialect, not certification;
  elapsed user/realtime are job-relative approximations.
- Transfer/black generation/undercolor removal procedures are sampled on a bounded
  grid using the restricted calculator evaluator. Transfer affects contone path,
  image and shading output. Screen, halftone and color-rendering descriptors are
  retained; physical halftone screening and general CRD execution are not
  reproduced. Indexed palettes, Separation and DeviceN with bounded calculator
  tint transforms, and CIEBasedA/ABC matrix conversion and CIEBasedDEF/DEFG table interpolation with white-point adaptation
  are supported for vector marks and bounded ImageType 1, coextensive Type 3 and Type 4 dictionary images. Native PDF can preserve vector spot names and tint
  functions; SVG/Java2D use alternate contone colors, not physical plates.
  Custom-space images are converted to contone RGB; native separation image
  planes and arbitrary CIE decode procedures remain open.
  Device CMYK overprint is retained for unprofiled native PDF vector marks,
  CMYK images and native painted stencils. One-bit stencils also support
  Separation and DeviceN via the vector tint function resource.
  [InkPlateRenderer](USER_GUIDE.md#duplex-and-vector-plates) supports explicit
  vector colorants, native CMYK rasters, painted stencils and successive
  Type 3 threshold screens on a plate. Separate and row-interleaved ImageType 3 masks
  can use a bounded common grid. Row interleaving requires an integral
  ratio in either direction between mask and data row counts.
- Format zero disables binary token recognition in streaming input and
  token. Pretokenized programs retain their original token boundaries.
  Binary-object input and output support short and extended-length sequences,
  numeric/name/string/boolean/null/mark/array/procedure records in formats 1–4,
  including nested arrays. Binary scalar tokens, homogeneous numeric arrays and
  standard indexed system names are supported. Output uses system indices
  for the 226 known names. Repeated non-indexed names share a byte range,
  separate from mutable strings. Use tag zero for Ghostscript input. Nonzero
  response tags are accepted by this reader for local round trips.
  For real numbers, native real tokens choose the
  little-endian convention. Job-local user name indices, executable strings and shared or cyclic
  literal arrays are supported. Executable array cycles survive decoding and bind.
  Overlapping string and literal array intervals preserve aliasing on input and output.
  Unreferenced gaps in backing strings are excluded from serialization.
  Bound operators use immediate name lookup at decode time. A redefined name
  at the receiver can still change semantics. Literal and executable views share storage
  across cvx, cvlit, getinterval and binary sequences. A write invalidates
  compiled code for the next invocation. A running frame reads subsequent
  cells directly after a write, including writes through overlapping aliases. Mutable byte strings and their
  intervals are read one byte at a time by forall, including writes to later bytes.
- Composefont supports multiple TrueType CIDFontType 2 descendants, Identity-H
  and Identity-V, explicit code spaces, CID char/range and notdef char/range,
  usefont and usecmap. TrueType vertical metrics use vhea/vmtx. A bounded
  CIDFontType 0 path accepts direct GlyphData Type 1 charstrings with FDArray
  and CIDMapOffset. Streaming Binary and Hex StartData and Private SubrMap
  offsets are supported. See [CID data handling](CID-PROVENANCE.md)
  for decoding, validation and storage limits. Type 0 Identity-V uses explicit sbw displacement.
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

## Adobe summary cross-check

Run `python3 scripts/audit-plrm.py`. The [transcription](plrm-8.1.txt)
covers distinct names in the [third edition, section 8.1](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=519).
It groups repeated signatures, excludes error identifiers and includes
inustroke from the insideness tests. It distinguishes dictionary entries
from opcode dispatch and identifies the four startup/interactive names
outside this batch interpreter. Section 8.1 omits some procedure sets.
This check does not validate operand combinations or error behavior.

## Additional implementation boundaries

- Type 1 and embedded TrueType cache counters use logical bytes per glyph and path segment. Limits
  and reclaim invalidate caches. They do not measure JVM heap usage.
- HalftoneType 3 threshold matrices are preserved as PDF Type 6 halftones.
  Physical output depends on the viewer and printer. The preview stays contone.
- ImageType 3 supports independent bilinear sampling of mask and color
  within the image budget. Ghostscript can retain a hard edge at 72 dpi.
  Interpolate requests reach Java2D, SVG and PDF. ReusableStreamDecode
  provides bounded seekable input with Filter and matching DecodeParms.
  Chains may use the supported decoders. Nested reusable streams are rejected.
- Browser tests sample actual pixels for streamed CID subroutines, executable
  strings and interpolated images with both mask sampling policies.

## Reference inventory and execution limits

Run `python3 scripts/audit-plrm.py` for the section 8.1 transcription.
ConformanceInventoryTest resolves these names in both execution modes.
338 of 343 distinct names have operator registrations, including partial
implementations. The remaining five are dictionary entries. The bounded
executive reads one host-provided virtual %stdin stream per invocation.
It calls prompt once, supports echo on consumed input and writes only to
authorized %stdout. Start dispatches to executive. This subset has no
terminal editing, device boot sequence or interactive recovery after errors.

Type 1 color rendering dictionaries support MatrixPQR, TransformPQR,
RangePQR, MatrixLMN, EncodeLMN, MatrixABC, EncodeABC and RGB or CMYK
RenderTable output. TransformPQR uses a bounded calculator with read-only
access to source and destination white and black point arrays. Arbitrary
VM operators are unavailable. CMYK table output converts to the configured
display color space and does not preserve native ink planes.

## Independent reference-inventory audit

Run `python3 scripts/audit-reference-operators.py` (optionally `--gs PATH`).
It reports registry status and whether each name is a native operator in the
installed Ghostscript system dictionary. On local Ghostscript 10.05.1, the
non-dot native set contains 344 names. The file `ghostscript-classification.tsv`
records seven registered names and 21 other names provisionally categorized as implementation, host/device, display,
application, or optional operators. The classification is a discovery audit,
not an independently certified Adobe inventory; Ghostscript also implements
some standard names as procedures. The script flags previously unseen names.
A complete independently reviewed Adobe edition inventory and per-operator
semantic certification remain necessary.

References:
- Adobe PostScript Language Reference, third edition, sections 3.14 and 4.8
  (binary encoding and graphics); operator reference in chapter 8.
- Adobe Technical Note 5014, *Adobe CMap and CIDFont Files Specification*.
- Adobe Technical Note 5012, *The Type 42 Font Format Specification*.
