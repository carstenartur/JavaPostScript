# Raster clipping at fractional boundaries

PLRM third edition §7.5.1 distinguishes coverage of fills and clipping
paths from sampling an image. Apply the coverage test to each clip before
intersecting its pixels with the parent. Two disjoint subpixel strips can
therefore allow the same column through. An image still selects its own
pixels by centre position.

## Host behavior

The explicit LanguageLevel 1, 2 and 3 interpreters retain the clipping
geometry and mark it for pixel coverage. The Java2D renderer and direct
polygon writer share a rectangular window rule. At each edge the first
pixel is the floor of the lower coordinate and the exclusive end is the
ceiling of the upper coordinate. A rectangle with bounds 2.5 through 7.5
in each direction includes six rows and columns. A larger image clipped to
that rectangle consequently covers 36 pixels. An image placed directly at
the same bounds samples five rows and columns.

For other paths Java2D normalizes the winding rule and implicit closing
edges before intersecting blocks of pixels with the resulting area. Empty
blocks are skipped, complete blocks are emitted together and boundary
blocks are subdivided down to single pixels. A hole that covers only part
of a pixel leaves the pixel available. Coincident contours that cancel
each other and lines with zero enclosed area leave the clip empty.

Compatibility jobs and manually constructed clips retain the previous
sampling behavior. The geometry returned by clippath and the paths supplied
to PDF and SVG writers retain their original coordinates. Final rasterization
of these vector files remains under the control of the viewer.

## Validation and limits

RasterClipCoverageTest compares membership across the two JVM preview
modes. Tests cover image placement, half-pixel edges, independent nested
clips, nonzero and even-odd winding, the empty region, a triangle and a
circle. A 600 dpi check compares full rendering and strip replay of a
900 × 900 page. Other probes check graphics restoration, path immutability,
the compatibility profile and the original Clip constructors.

The general adapter falls back to native Java2D clipping for more than
1,024 input segments, transformed dimensions of 100 million pixels or
greater, more than 65,536 emitted rectangles or a subdivision budget of
16 million block visits divided by the normalized segment count. In
these cases boundary membership can differ from fill coverage. The
preview can have different edge alpha from a binary marking device.
The review covers pixel membership under these host limits.

## Nonuniform pens

For a single straight segment the Level 2 and 3 adjustment uses the
length of the transformed pen projected on the line normal. Tests cover
a pen scaled by (2, 3) on horizontal, vertical and diagonal segments
at two pixels per point. The three fitted widths in user space differ.
All three project to one device pixel. The original CTM, dash metric
and currentlinewidth remain intact.

For compound paths, PortableStroke flattens the curves and splits
dashes in the original user space. DeviceStroke receives each painted
run with its actual joins and ends. For a unit tangent u and pen
matrix M, the projected scale normal to the path is
`abs(det(M)) / length(M u)`. Multiply by pixels per point and the
requested width, then round to a whole pixel with a one-pixel minimum.
Dividing by twice the normal scale in pixels gives the local radius.
This allows consecutive segments to use different radii without
changing the global dash pattern. A shared vertex satisfies both
axis-aligned snapping constraints when adjacent segments turn a corner.

The outer offset lines meet at a miter unless the limit requires a bevel.
Round joins interpolate between the neighboring radii. Round caps and
joins use bounded polygonal arcs. The maximum is 256 steps per arc and
100,000 segments in the expanded path. The interpreter charges the
job for the work. Paint and pattern clipping consume the same nonzero
fill. Strokepath and instroke use its union boundary.

VariablePenTest covers an elbow in both directions. Its legs project
to one and three pixels with a pen scaled by (2, 1). Additional cases
check a 600 dpi oblique segment, dash phase through a corner, open and
closed seams, the miter limit, all cap and join styles and unchanged
caller state. GraphicsFeatureTest checks the closed cubic variant.
Shared pen programs retain the same interior and exterior observations
on all three engines. All four new Level 3 predicates also agreed with
the external Ghostscript comparison.
