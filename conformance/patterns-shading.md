# Patterns and smooth shading

The review covers makepattern and setpattern at Levels 2 and 3 and shfill at
Level 3. References are the PostScript Language Reference, third edition,
§§4.8, 4.9 and 8.2. The paintops cases are original PostScript programs and
pixel probes shared by the JVM, JavaScript and Wasm GC builds.

## Semantics checked

- A pattern instance is a local read-only shallow copy with an Implementation
  entry. The prototype remains distinct. Construction checks required entries,
  access, paint and tiling modes, bounding coordinates and nonzero steps.
- Tiling retains creation-time graphics attributes and font selection while
  using the destination clip. Uncolored tiles use the selected base ink.
  Nested colored tiles are supported with identity cycle detection, at most
  16 active tiling patterns and at most 4,096 tiles per invocation.
- A Pattern space starts with an empty pattern in explicit profiles. The
  compatibility mode preserves its previous undefinedresult on empty use.
  A selected colored pattern returns only its dictionary from currentcolor.
- Direct shfill preserves the path and ignores Background. Pattern painting
  clips Background to the painted area and shading BBox. Samples cover all
  seven shading types, including both patch formats, both extension directions,
  Separation, None and DeviceN. Error cases exercise dictionary and array
  access, missing entries, malformed coordinates, types and radial geometry.

## Scope

Device, CIE and tint spaces support shading types 1–7. Alternate colors
are computed while the VM is live. A Type 1 surface uses a 33 × 33 grid.
Axial and radial shadings, scalar tints and functions on meshes and patches
use 513 samples. Each alternate component has 16 bits of precision.
Direct multicomponent meshes and patches convert the vertex colors before
interpolation. Nonlinear color transforms and sharp transitions are thus
approximate. Shadings use the alternate ink on the host plate renderer.
Uncolored tiles also accept
Indexed, CIE and tint bases. Tile placement does not emulate printer-specific
pixel adjustment, caching or antialiasing. A file-backed pattern mesh needs a
seekable virtual stream. Calculator and sampled functions retain the limits
in [the implementation profile](../docs/CONFORMANCE.md).

Ghostscript 10.05.1 matched 33 of the 41 new Level 3 predicates. Differences
involve three restricted inputs (BBox, Extend and Function), three pattern
selection cases (implicit base, forged pattern and missing base), and two
missing entries (Coords and DataSource). The tests keep the specified base
selection and explicit access and missing-key checks visible. The 16 graphics
cases use project-defined pixel expectations independently of that comparison.
