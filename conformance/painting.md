# Painting and clipping

This review uses the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.14.5, 4.4, 4.5, 4.6.5 and 8.2. The shared tests use original
paths, number strings and interior pixel samples.

## Current path (Levels 1–3)

- `fill` and `eofill` implicitly close open subpaths for painting.
  Two nested contours in the same direction distinguish nonzero winding
  from even-odd inclusion. `stroke` distinguishes explicit closing segments
  from open ends. All three clear the path and leave color and width intact.
  Saving graphics state before painting permits reusing the original path.
- `clip` and `eoclip` intersect the previous clip with the region selected
  by the respective fill rule. Neither consumes the path. The shared
  predicates inspect the current point after successive operations.
  The rendering tests paint through the resulting clip.

## Rectangles (Levels 2–3)

The three operators accept four numbers, a readable sequence of quadruples
or a binary number string. Tests cover empty and packed sequences, fixed
point values, both byte orders, incomplete and unreadable operands, and
the error command. `RectanglePaintingTest` also compares IEEE samples.
The sign of either dimension may change. The contours all have the same
orientation so an overlap remains inside the union.

- `rectclip` intersects the clipping path and clears the current path.
- `rectfill` and `rectstroke` keep the original path. For each operand
  form `rectstroke` accepts a trailing matrix. Only the pen uses the
  concatenated matrix. Tests inspect stroke width in the rendered image,
  path coordinates, matrix order and restoration for the next drawing.

The language predicates erase marks before the harness draws its result.
Graphics cases exercise the marks themselves. Pixel samples avoid edges.
Antialiasing, device-dependent stroke adjustment and full pattern and
clip resolver support have separate scope.
