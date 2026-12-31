# Type 3 cache devices

The original cacheglyph fixtures exercise Adobe PLRM third edition §§4.8,
5.4 and 8.2 (setcachedevice and setcachedevice2).

Both operators declare the advance and glyph bounds once per builder.
The dual form also supplies the vertical advance and displacement from
the horizontal origin. Probes check both writing modes, fractional metrics,
transforms, stringwidth and pixels at the displaced origin.

A cache declaration prevents color changes and sampled images through
the end of the builder, even when storage is disabled. A stencil may still
be painted in the caller's color. Tests cover invalid contexts, repeated
declarations, insufficient operands and invalid numeric types.

Only single eligible masks are reused. The transformed bounding box and
actual mask size both have to fit the budget. Other glyphs are executed
again. Printer-specific cache counters, eviction and marks outside the
declared bounds are outside this review.
