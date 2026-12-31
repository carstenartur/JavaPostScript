# Built-in encoding vectors

PLRM third edition §§5.3, 8.2 and Appendix E. The reviewed dictionary
entries return stable, readable, non-writable arrays. The encoding.* probes
check the shape, all element types, representative selectors (including
undefined slots), copying, write protection and, from Level 2, resource
identity and global allocation. EncodingVectorsTest traverses both vectors
and checks host mapping coverage for all 222 distinct defined names.
The common low range differs at code 45. ISO selectors for accents below
160 must resolve by glyph name, independently of the input byte.

This covers the two named arrays. It does not certify every font's outlines,
substitution policy, or support for other character collections. The host
provider still determines which outlines are available.
