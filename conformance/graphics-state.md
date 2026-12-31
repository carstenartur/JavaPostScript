# Graphics state, line parameters and device colors

This review covers eight bindings in Levels 1–3. It follows the
[Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§4.2, 4.5, 4.8, 7.2, 8.2 and Appendix B. See the entries for
`gsave` and `grestore` on pp. 603–604 and `setdash` on pp. 666–667.

## Graphics state boundaries

Saving a graphics state captures the current path, transformation, font,
line settings, color, device and clipping information. The new state
starts with an empty clipping path stack. If that stack is exhausted,
`cliprestore` borrows the clip of the most recent saved state without
popping it. Restoring graphics state leaves earlier marks, operands and
dictionary assignments intact.

A `gsave` frame is consumed once. The implicit graphics frame of a VM
save remains available through repeated `grestore` calls until VM restore.
In an explicit profile without either kind of frame, `grestore` leaves
an unencapsulated job alone. Compatibility retains its empty-stack error.
The implementation allows 128 stacked graphics frames. The next push
reports limitcheck without losing a frame. Hard execution limits
continue to terminate the job.

## Line parameters

- `setflat` clamps numeric input to the supported interval 0.2–100.
  The tests cover the endpoints, nonnumeric or missing input, and
  preservation across VM and graphics saves. Curve tessellation and
  device-specific rasterization are separate concerns.
- `setdash` accepts readable numeric sequences within the host array and
  execution limits, including packed procedures and patterns longer than
  the example limit in Appendix B. Empty means solid. Negative elements
  or a nonempty all-zero pattern give rangecheck. The phase may be
  negative. Each subpath restarts the pattern. The state retains the
  original array for currentdash and a numeric snapshot for drawing.
  Changing the array alone does not reinstall the pattern.

## Device colors

`setgray` and `setrgbcolor` select their device color space and clamp
each component to the unit interval. The tests cover component order,
operand type and count, current path preservation, graphics saves and
rendering. `currentgray` and `currentrgbcolor` return reals. The tests
include gray replication, weighted RGB conversion, CMYK queries in
Levels 2 and 3, and output stack limits. These bindings do not establish
full coverage of non-device spaces, overprint, halftones or transfer
functions.

The shared programs include earlier line parameter fixtures.
[GraphicsBoundaryTest](../src/test/java/io/github/carstenartur/postscript/GraphicsBoundaryTest.java)
adds nested saves, overflow recovery, empty-stack behavior and dash
mutation. [GraphicsParameterSemanticsTest](../src/test/java/io/github/carstenartur/postscript/GraphicsParameterSemanticsTest.java)
checks access restrictions and query overflow.
