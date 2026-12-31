# Graphics state objects, clipping and the null device

Original snapshots probes cover 12 operators and 26 operator/level rows
under PLRM third edition §§3.7, 4.2, 4.4 and 8.2.

- gstate captures the current state and both font selections. Access views
  share the underlying object. currentgstate and copy replace its contents.
  Local updates participate in save and restore. Global objects reject local
  dash arrays, fonts, procedures, rendering and halftone dictionaries, patterns
  and custom color space references before changing the destination.
  The device check covers Install, BeginPage, EndPage and PolicyReport
  so a global snapshot cannot reactivate local callbacks after restore.
  Failed currentgstate and copy leave the original state usable.
- setgstate replaces the clip and current path. It leaves the gsave stack
  intact. grestoreall stops at the latest VM save or the first graphics frame.
  Empty stack cases describe the unencapsulated job in this host.
- The Level 3 clip stack follows the current state. cliprestore can also use
  the saved clipping path without popping the enclosing graphics state.
  initgraphics resets CTM, path, clip, color and line parameters, retaining
  smoothness, stroke adjustment and the clip stack. clippath uses the host
  geometry provider or the bounded portable resolver. Curves and complex
  intersections remain subject to its approximation and segment limits.
- nulldevice uses the origin as its clipping path and an identity default
  matrix even for a scaled raster host. Page output leaves the state intact.
  Pixel probes check restored clips and suppression of null-device marks.
  Stroke adjustment and smoothness queries test graphics state semantics.
  Device-specific pixel alignment and subdivision remain renderer dependent.

Ghostscript 10.05.1 matched 43 of the 51 new Level 3 predicates. Three global
snapshot cases encountered invalidaccess with its starting state. Two
grestoreall cases, cliprestore with an empty stack, smoothness after
initgraphics and page output on the null device also differed. These results
are recorded separately from execution on the three project targets.
