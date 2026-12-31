# Path conversion and form execution

Original `pathform.` programs and pixel samples exercise PLRM third edition
§§4.4, 4.7 and 8.2, including Table 4.4.

- Flattening leaves straight paths alone. Cubics use bounded recursive
  subdivision in page space. Reversal exchanges cubic controls and retains
  the closing edge at the end of each closed subpath. The order of separate
  subpaths is implementation dependent.
- Strokepath replaces the path with the outline and leaves the pen settings
  unchanged. The bounds probes disable device-specific stroke adjustment
  where available to compare geometric outlines. The portable resolver
  approximates curves and round caps with polygons. Automatic pixel
  alignment and exact device hairline geometry are outside this review.
- Levels 2 and 3 validate type 1 forms before installing a private null
  marker and freezing the original dictionary. Each call checks the live
  arrays, concatenates the form matrix and clips to the bounding box.
  This host always executes PaintProc without caching. A checkpoint
  protects the caller's graphics and font stacks even on stop.
- Ghostscript 10.05.1 reports undefined for FormType 2 and accepts a
  numeric PaintProc in the external probes. This host uses rangecheck
  for an unsupported form type and typecheck for a non-procedure.
