# User paths and hit tests

The Level 2 and 3 probes in the `upaths.` group exercise the operand
contracts in PLRM third edition §§3.14.5, 4.6 and the operator entries
in §8.2. All examples are original synthetic geometry.

- Encoded paths accept a numeric array or a homogeneous number string.
  Probes cover truncation, read access, repeated opcodes and initial positioning.
- The optional stroke matrix transforms the pen after construction. Queries
  preserve the original path and CTM. Ustrokepath replaces the current path.
- Hit tests ignore clipping. Point probes use the device pixel for explicit
  raster output and geometric containment otherwise. Curves and region overlap
  use finite approximations. Tangencies and very small intersections remain
  sensitive to the backend and tolerance.
- Cache storage and eviction are implementation choices. Tests check limits,
  content changes and save boundaries without assuming a particular hit rate.

Ghostscript differs on six predicates. The suffixes are `setbbox.union`,
`uappend.relative`, `uappend.repeat`, `setucacheparams.negative`,
`ustrokepath.pen` and `inustroke.region-pen`. These distinguish accumulated
bounds, path grammar, lower limits and transformed outlines. The upath prefix test accepts both the executable name and the operator per §8.2. The external
comparison is diagnostic and does not establish full device equivalence.
