# Font registration and lookup

The reference is the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.7, 3.9, 5.2, 5.10, 5.11 and 8.2, including Tables 5.2, 5.3, 5.11 and
5.12. The shared programs use original Type 3 dictionaries.

## definefont

In explicit profiles, registration checks the dictionary structure before
publishing the new binding. Tests cover malformed matrix entries, missing
fields, invalid builders, unsupported types, read-only inputs, identity,
and insertion of FID. Level 1 needs spare capacity and rejects an existing
identifier. Levels 2 and 3 allow aliases of an already registered instance.
The compatibility mode keeps its legacy minimum dictionary requirements.

The allocation mode determines the lifetime of a new binding. A local
binding can shadow a global one. A global definition removes the local
binding and cannot retain a local instance. A local restore can expose
the prior binding. A failed replacement leaves the old instance available.

[FontRegistrationTest](../src/test/java/io/github/carstenartur/postscript/FontRegistrationTest.java)
also exercises composite keys, global encodings, registered descendants,
default escape and shift bytes, and type and identifier insertion for
synthetic bitmap CIDFonts. These checks cover resource registration.
They do not certify every font program, CID decoder or CMap.

## findfont

The explicit profiles expose an executable procedure so that bind leaves
the name available for later replacement. Lookup accepts equivalent names
and strings, returns the registered instance and respects local and global
visibility. Font-category resource lookup shares the directory. The host
uses built-in families and selected aliases. Unknown names without a
substitute raise invalidfont. No external font loader is required.

## Comparison

Ghostscript 10.05.1 permits the Type 3 fixture without FontBBox and reports
invalidfont for an unregistered read-only dictionary. The project requires
FontBBox per Table 5.3 and reports invalidaccess when FID cannot be inserted.
The two Level 1-only probes for capacity and repeated registration do not
participate in the Level 3 comparison.
