# Open requirements after the 169-row review

The [live matrix](README.md#read-the-matrix) remains authoritative.
Each line below identifies the level-specific work still preventing a
1.0 decision. The reviewed device absences are recorded separately.

| Requirement | Levels | Remaining verification |
| --- | --- | --- |
| inventory-review | 1, 2, 3 | Independent human review of the reference and applicable corrections |
| font-types | 3 | Verify a Type 14 face from a product sample against an independent implementation. |
| base-formats | 3 | Verify the binary layout of a matched master and descriptors and implement its reader. |

Both font rows depend on the same product-specific binary format.
[Chameleon tests](chameleon.md) exercise a shared master, two original
designs and the public PostScript interface with a host-supplied test
reader. The default VM leaves Type 14 unavailable. The synthetic encoding
provides no evidence of Adobe binary compatibility.
The separate [CFF1 Expert encoding and charset tests](font-interactions.md)
exercise named and encoded glyphs on original, synthetic font sets.

The [raster tests](raster-clip.md) check fill and clip boundaries and
Level 2 and 3 stroke adjustment. [Font traversal](font-traversal.md) covers mixed
mappings and CID-keyed CFF font sets. The [filter tests](filter-parameters.md)
and [device screens](halftones.md) cover the previously open decoder
and threshold cases. Each report records its implementation limits.

The [font](font-interactions.md), [device](output-pipeline.md),
[graphics](graphics-features.md) and [runtime](runtime-boundaries.md)
reports describe the boundaries of each implementation. Physical
hardware at Levels 2 and 3 and full in-RIP trapping marks at Level 3
are unavailable on the virtual device.

## Inventory check

The [Level 1 and 2 cross-check](level12.md) independently reconstructs
bindings from the printed reference and records corrections and ambiguities.
It supplements the earlier name and procedure checks below.

The cross-check found all 343 distinct names from §8.1 and the 33
ProcSet entries from Appendix A. It exposed missing Level 3 idiom
recognition and missing resource reports for FontTypes 9–11. The
corresponding tests exercise both operations and their level gates.
FunctionType 4 is an extension to Table 3.12. The reference identifies
serverdict and its exitserver method as historic compatibility features
(§3.7.7 and §8.2). This standalone VM does not expose a server loop.
The optional internaldict is outside the standard registry. The third
edition discusses second-edition corrections in Appendix A.2.5.
Counting names cannot establish completeness of all parameter, font
and device variants. The independent release review remains pending.

## Reference rendering

The private regression run uses the first page of each of 1,250
hash-checked PS/EPS inputs, the recorded bounds and origin, 35 host
font files, the sampled CMYK transform and 600 dpi band rendering.
An earlier evaluation combined 914 cached reference rasters with 336
additional Ghostscript renders and checked two overlapping samples.
The [paired study](../benchmarks/ps600/README.md) runs both engines afresh
for every input and records their versions and cold process timings.
Neither test fonts nor documents are distributed here.

All 1,250 pages passed both thresholds, a normalized mean absolute RGB
error of at most 2% and an absolute RGB difference of at most 20% of
the reference ink, with nonempty ink on both sides. Across 10,095,711,354
pixels, 302 complete pages were exact. The
maximum errors were 1.3591% and 15.2154% respectively. The per-input
measurements were unchanged from the previous JVM reference run.
This comparison uses a configured host. It does not evaluate arbitrary
Fiji installations, later pages or every explicit language profile.
