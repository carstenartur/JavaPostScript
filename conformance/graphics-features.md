# Graphics and function behavior across operators

The references are the PostScript Language Reference, third edition, §§3.10,
4.2–4.10, 7.5.2 and Appendix A.1. The original MIT programs and pixel probes
named `joint.*` run through the shared JVM, JavaScript and Wasm GC suites.
The review combines these with the individual operator cases identified in
[reviews.tsv](reviews.tsv). The JVM also checks retained drawings, PDF output,
physical raster coordinates and ink plates in `GraphicsFeatureTest`.

## Paths, transforms and painting

- Three nested clips give different interior pixels after graphics restore
  and VM restore. Matrix composition and inverse tests include a singular
  transform followed by recovery, also on a 2 pixel/point raster with a
  translated origin and inverted vertical axis.
- Collapsed cubic segments under reflection exercise bounds and winding.
  Dash probes distinguish caps in the gaps and joins at corners. The raster
  tests straddle half-pixel width thresholds and compare stroke and outline
  geometry with adjustment on and off. The requested line width survives.
  On explicit Level 2 and 3 rasters a circular pen rounds to the nearest
  pixel width with a one-pixel minimum. Anchors snap along the normals
  of horizontal and vertical tangents. Moving the corresponding cubic
  handles by the same offsets preserves the endpoint derivatives, also
  where a closed curve repeats its start. Oblique segments with no such
  neighbors keep their direction. A 600 dpi hit test distinguishes a
  one-pixel diagonal from the unadjusted third-pixel width. For single
  straight segments, the width of a nonuniform pen is projected onto
  the device normal. See [raster clip coverage](raster-clip.md) for
  mixed widths and dashes on compound paths. Vector output retains continuous geometry.
- Ordinary and encoded user paths share the same hit tests. Reusing an
  encoded path before, during and after a reflected transform checks that
  caching cannot bind it to an earlier matrix. Truncated encodings and
  cache limits have separate operator cases.
- Nested named forms restore line and color state when the inner paint
  stops. Successful execution followed by VM restore removes both names.
  The form cases also cover bounds, matrices and access failures.

## Color, patterns and output

- State restoration crosses gray, RGB and CMYK with clipped components.
  Indexed endpoints, a nested tint alternate and CIE bases exercise both
  selection and painting. DeviceN uses asymmetric inputs to expose component
  reversals. CIEBasedDEF and CIEBasedDEFG each have a positive pixel probe
  and a short table case.
- With both paint types the cell deliberately paints past its box. The
  expected gaps and destination clip coincide. Uncolored tiles carry the
  selected base components and named inks across the cell callback.
  Recursive Pattern bases and restricted bases fail before selection.
- On the host plate renderer the same Separation stencil over cyan removes
  cyan on knockout and retains it on overprint. The spot plate receives both
  marks. Both plates retain their original values in the gap. A None ink
  leaves the destination unmarked. This checks host plate output within
  [the separation profile](separations.md).

## Images and functions

- Reflected two-row images and stencils distinguish row padding from data.
  Inverted planar Decode arrays are tested with a complete image and with
  one plane ending early. Independent mask and data exhaustion cases use
  ImageType 3. Mask interpolation changes alpha across adjacent pixels while
  retaining a hard color boundary. ImageType 4 tests inclusive raw color
  keys across all planes before inverted decoding.
- Function types 0, 2, 3 and the calculator extension 4 have endpoint and
  reversed Range cases. Tests distinguish a reciprocal on a positive
  domain from a pole, a discontinuous stitch from a bad bound, and a
  rewound sample stream from a nonseekable one. Missing keys, inaccessible
  arrays, dimensions and sample counts are checked separately.
  The one- and two-input sampled functions use linear or cubic interpolation.
  Cubic interpolation uses centered differences, repeating the end samples,
  with linear interpolation on any axis shorter than four samples.
  Numerical probes check interior values, first-input-fastest indexing,
  output clipping and preservation of Order in PDF.

## Shading

The shared cases cover all seven families, background clipping in a shading
pattern, direct path preservation and malformed dictionaries. A stitching
function with constant segments tests both sides of a discontinuity in
axial, radial, triangle, lattice, Coons and tensor geometry. The adjacent
patch cases reuse two corner values and a boundary curve, probing the pixel
on each side of the common edge. A JVM check evaluates a squared tint at
the center of a lattice. It must yield one quarter even though the endpoint
values average to one half. See [shading limits](patterns-shading.md) for
the color conversion and sampling approximations used by retained drawings.

In Level 3 a DeviceN alternate receives a tint for each entry in the names
array, even when a name occurs twice (PLRM §4.8.4). Repeated names use
the alternate representation because native plate lookup by name would
lose a component. Compatibility mode retains its duplicate-name check.

## Independent comparison

Ghostscript 10.05.1 agreed on 28 of 40 new language predicates. The other
cases cover nested Indexed/Separation, operands
remaining after stopped form execution, invalid stitching bounds, short
sample data, recursive and inaccessible pattern bases, missing Domain or N,
inaccessible function data and a noninteger Size. The project keeps its
explicit checks and error names for these cases. No reference interpreter
code, artwork or output is included. Pixel expectations use synthetic
geometry and color values.
