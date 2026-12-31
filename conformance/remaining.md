# Open requirements after the 169-row review

The [live matrix](README.md#read-the-matrix) remains authoritative.
Each line below identifies the level-specific work still preventing a
1.0 decision. The reviewed device absences are recorded separately.

| Requirement | Levels | Remaining verification |
| --- | --- | --- |
| inventory-review | 1, 2, 3 | Independent human review of the reference and applicable corrections |
| font-types | 3 | Type 14 names can be rejected, but the interpreter cannot construct a usable Chameleon face. |
| base-formats | 3 | A working Type 14 master and descriptor reader needs a documented format and valid test data. |

The two font rows refer to the same unsupported format in different
parts of the specification. The [PLRM §5.8.1](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=356)
describes the master and descriptor relationship but explicitly leaves
their representation undocumented. The virtual machine does not
advertise Type 14. Rejecting invalid input alone cannot verify it.
No external implementation or proprietary master has been imported.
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
914 cached reference rasters and 336 additional external Ghostscript
renders cover the corpus. Two additional direct renders check overlap
with the cache. Neither test fonts nor documents are distributed here.

All 1,250 pages passed both thresholds, a normalized mean absolute RGB
error of at most 2% and an absolute RGB difference of at most 20% of
the reference ink, with nonempty ink on both sides. Across 10,095,711,354
pixels, 302 complete pages were exact. The
maximum errors were 1.3591% and 15.2154% respectively. The per-input
measurements were unchanged from the previous JVM reference run.
This comparison uses a configured host. It does not evaluate arbitrary
Fiji installations, later pages or every explicit language profile.
