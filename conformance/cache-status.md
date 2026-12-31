# Glyph cache usage

Original glyphstatus probes cover the seven integers returned by cachestatus
(Adobe PLRM third edition §8.2, page 540). They check ordering, ranges,
the item limit, VM restoration and agreement with the user parameter.

This host accounts for outline segments and stored masks in logical bytes.
A shared budget caps bytes and glyphs across the native, embedded, CID
bitmap and Type 3 caches. The face count includes loaded program faces,
nonempty bitmap fonts and distinct Type 3 font and linear transform pairs.
Translation and recoloring reuse a mask. JVM tests check cache hits, scale
changes, a zero admission limit and operand stack overflow.

The reported sizes describe the portable interpreter. Heap allocation,
printer compression ratios and vendor eviction strategies are outside
this review.
