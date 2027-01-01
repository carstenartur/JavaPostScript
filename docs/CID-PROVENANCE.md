# CIDFontType 0 data provenance

## Scope and evidence

This review covers streamed `StartData` and the offset-based `SubrMap`
reader. It compares the repository history with the public specification.
No Ghostscript source or initialization file was consulted for the revision.

| Repository evidence | Finding |
| --- | --- |
| [PR #201](https://github.com/carstenartur/JavaPostScript/commit/9256e6fef648d6b4f99b775bd9bed78e4afc16b4) | Horizontal CID composition predates the streamed reader. |
| [PR #202](https://github.com/carstenartur/JavaPostScript/commit/a6a2fb4b09fffab2ed3bdf64cc78fafe12f140f6) | The Type 0 glyph lookup already handled direct glyph data. |
| [PR #203](https://github.com/carstenartur/JavaPostScript/commit/18eef3360f49d07663a762b9db28405d5ce7f875) | Introduced the streamed data reader, private subroutine extraction and the [inspection disclosure](https://github.com/carstenartur/JavaPostScript/blob/18eef3360f49d07663a762b9db28405d5ce7f875/CLEANROOM.md) together. |
| [Reviewed baseline](https://github.com/carstenartur/JavaPostScript/blob/68c6d48d56f5904c4583724a35f912daa6d2b5b9/src/main/java/io/github/carstenartur/postscript/Interpreter.java#L2209-L2244) | The two readers still matched #203 apart from dictionary cleanup through `leave()`. |

The historical disclosure records a cross-check against installed Ghostscript
initialization files. The reviewed materials do not name the files, passages
or precise influence on design. The review found no evidence of a source
transfer, but cannot reconstruct every historical input. The reviewer saw
the previous Java implementation. This was a specification-based rewrite
within the project, without a separate clean-room team. It does not change
previously published releases.

## Derivation and checks

Adobe Developer Support, [*Adobe CMap and CIDFont Files Specification*](https://adobe-type-tools.github.io/font-tech-notes/pdfs/5014.CIDFont_Spec.pdf),
Technical Note 5014, version 1.0, 11 June 1993.
The reviewed PDF has SHA-256 `f8a51fc50d252dd3fdaead19a32b7110a3d23ceb99758cc407c1597d862ba511`.

- Section 4.3, pp. 39–41. Read the declared number of decoded bytes. In
  Binary mode keep every payload byte. In Hex mode accumulate nibbles,
  skip PostScript whitespace, pad a final high nibble with zero and
  require the end marker. The previous reader accepted a missing marker,
  skipped extra control characters and rejected odd digit counts.
  Register the font only after decoding succeeds and remove the two
  defining scopes. The VM keeps a contiguous payload with byte offsets.
  The file-backed installation procedure is outside this subset.
- Pages 32–33, Figure 5. For N subroutines read N + 1 unsigned big-endian
  boundaries starting at SubrMapOffset. Check that they fit the data
  section and never decrease before slicing adjacent intervals. The
  implementation supports absolute byte offsets, with SDBytes from 1 to 4.
  It does not implement alternative index-based storage.

The [reader](../src/main/java/io/github/carstenartur/postscript/CidData.java)
uses the project's lexical tables and execution budget. The
[CID operators](../src/main/java/io/github/carstenartur/postscript/CMapOperators.java)
handle allocation, dictionary scopes and Type 1 integration.
[FontSetLoader](../src/main/java/io/github/carstenartur/postscript/FontSetLoader.java)
also uses the byte reader. The existing CIDMap and Type 1 execution paths
remain in place. [CidGlyphMap](../src/main/java/io/github/carstenartur/postscript/CidGlyphMap.java)
accepts entries spanning strings, a compatibility allowance beyond PLRM
Table 5.17.

## Reproduction

Run `mvn -Dtest=CidDataTest,PublicationRegressionTest test` with JDK 25.
The [new synthetic cases](../src/test/java/io/github/carstenartur/postscript/CidDataTest.java)
cover stream alignment, malformed input, scope checks and offset arithmetic.
For example, a table at byte 2 uses three-byte entries 256, 258 and 261.
The two extracted programs must have lengths 2 and 3. The existing
[regression fixture](../src/test/java/io/github/carstenartur/postscript/PublicationRegressionTest.java)
exercises a real subroutine call in both encodings. The
[browser test](../browser/test-browser.mjs) adds a final unpaired nibble
after that fixture's glyph data and checks the rendered result.
