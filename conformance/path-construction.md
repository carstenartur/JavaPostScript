# Path construction and inspection

## Path construction, enumeration and bounds

This review covers 11 operators at LanguageLevels 1, 2 and 3. It follows
Adobe's [PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§4.3–4.4 and 8.2, including the outline protection rules under
`charpath` (p. 541), the path queries (pp. 631–633) and `setbbox`
(pp. 657–658).

- `newpath` clears the current point, subpaths and declared bounds.
  Restoring saved graphics state restores the old path. A `moveto` or
  `rmoveto` replaces a preceding move if it began an empty subpath.
- `lineto`, `rlineto`, `curveto` and `rcurveto` append absolute device
  points. Relative operators transform distances using the linear part
  of the current transformation matrix (CTM). All three offsets of
  `rcurveto` start from the same point. Tests include zero-length lines,
  fractional coordinates, shear, singular matrices and translations
  large enough to lose precision in an inverse transformation.
- `closepath` leaves an empty or already closed path unchanged. Closing
  returns the current point to the beginning of that subpath. A line or
  curve following a close starts a new subpath there, including in the
  path delivered to a renderer. The tests inspect both the sequence of
  emitted segments and pixels inside and outside independent subpaths.
- `currentpoint` reports real coordinates in the current user space.
  `pathbbox` includes curve control points and maps all four corners of
  the device bounds back to user space. Tests cover a declared box, a
  single move and a trailing move after a line. Only Level 1 includes the
  trailing move in that last case.
- `pathforall` validates all four procedures before enumeration and takes
  a snapshot of the path and inverse transform. An empty path needs no
  inverse. Cases cover callback order and arguments, real result types,
  execute-only and packed procedures, changes to the path and CTM inside
  callbacks and early termination with `exit`.

Missing coordinates or procedures raise `stackunderflow`. Bad operand
types raise `typecheck`. The programs check `nocurrentpoint` for operations
requiring an existing point, `undefinedresult` when an inverse is
unavailable and `rangecheck` for appends outside explicit bounds.
`PathConstructionSemanticsTest` checks each coordinate of a rejected
cubic, access checks in every callback position and `stackoverflow`
with a reduced operand limit. The implementation uses the execution
budget to bound ordinary path growth. A test exceeds the typical 1,500
elements in Appendix B and separately exhausts a small host budget.

Level 1 protects all outlines obtained through `charpath`. In Levels 2
and 3 the host can identify protected fonts through
`FontMetricsProvider.protectedOutlines`. The default provider marks
none. Enumeration of protected outlines and export via `upath` raise
`invalidaccess`. Tests follow protection through saved state, clipping
and path transformations, and verify that starting a fresh path allows
enumeration again. The synthetic font in the shared probes draws a
triangle with an original Type 1 character program. This review covers
the path queries for supported fonts. Font decoding, `charpath`,
`upath` and `setbbox` remain separate review items.

The `pathop.` fixtures comprise 66 predicates (181 level cases) and
two graphics programs (six level cases). They passed on the JVM with
both list and packed path storage. A separate Ghostscript 10.05.1
process agreed with all 63 applicable Level 3 predicates. The singular
`pathforall` case compares the error name because a continuation can
report its own command name. The compatibility profile retains legacy
coordinate rounding, numeric representation and emitted path shape.

## Circular arcs and rounded corners

The operator review follows Adobe's [PostScript Language Reference,
third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§4.4, 4.6 and 8.2, pp. 530–534. It covers `arc`, `arcn` and `arcto` at
Levels 1–3 and `arct` at Levels 2–3.

- `arc` and `arcn` measure endpoint angles in degrees. Only sweeps in
  the opposite direction wrap. Additional turns in the requested
  direction affect winding. The path starts with a move if empty and
  a line otherwise, even when both ends of that line coincide.
- Each cubic spans at most a quarter turn in user space. A zero sweep
  emits a degenerate cubic. A nonuniform CTM maps a circle to an ellipse.
  Cubic approximation and floating point arithmetic can affect controls
  and bounds. The shared tests check direction, endpoints, multiple
  revolutions and interior pixels without requiring identical controls.
- `arct` and `arcto` compute the two tangent points on the extended
  lines. A connector is needed only if the first tangent differs from
  the current point. A separate Ghostscript 10.05.1 probe recorded a
  zero-length line at a coincident first tangent. The JVM regression
  follows the condition in §8.2. Collinear lines lead to the corner.
  An empty direction vector or a singular inverse CTM signals
  undefinedresult. An absent current point signals nocurrentpoint.
- `arcto` returns the four user-space coordinates as reals. Only
  `arc`, `arcn` and `arct` are permitted in user paths. Explicit levels
  accept signed radii as observed in the independent comparison.
  Compatibility retains its earlier radius checks and path geometry.
- An unrepresentable segment count signals limitcheck before modifying
  the path. Long sweeps are checked against the execution budget before
  iteration and charged per curve. A late setbbox failure restores the
  previous path and current point, including with packed storage.

The `arcop.` fixtures cover 109 language predicates and six image
programs. A separate Level 3 Ghostscript 10.05.1 process agreed with all
109 language predicates. Shared error programs exercise every missing
operand count and every incorrect operand position. `ArcSemanticsTest`
also covers near reversals, cardinal axes, large sweeps, rollback and
the separation between a catchable path limit and host budget exhaustion.
