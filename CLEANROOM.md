# Implementation provenance

JavaPostScript is an independent Java implementation of PostScript and EPS.
The language reference is Adobe's *PostScript Language Reference*, third
edition. Format-specific references and supported subsets are listed in
[Conformance](docs/CONFORMANCE.md). The [development disclosure](AI-DEVELOPMENT.md)
describes the role of generative AI.

## How we establish behavior

1. Identify a public specification and the relevant section or table.
2. Describe the observable behavior, including error cases. Construct small
   inputs from the published rules and derive expected results.
3. Implement the behavior in the project's Java code. Keep references,
   test inputs and expected results reviewable with the change.
4. Use Ghostscript as an external black box for comparisons. Record the
   version, input, settings, tolerance and any difference. A match is
   evidence about behavior only.

Do not use third-party interpreter source, initialization programs or
decompiled code as implementation templates or as input to a coding
assistant. Disclose any prior exposure relevant to the change. See
[Contributing](CONTRIBUTING.md) for what to include in a pull request.

## Historical CID review

During the work on [PR #203](https://github.com/carstenartur/JavaPostScript/pull/203),
installed Ghostscript initialization files were inspected to cross-check
`StartData` and subroutine handling. The original disclosure does not
identify the files or passages. The [CID provenance review](docs/CID-PROVENANCE.md)
records the evidence and the subsequent replacement of the affected readers
using Adobe Technical Note 5014. The project makes no claim of formal
separation between specification and implementation teams.

## Chameleon

The [design and evidence record](conformance/chameleon.md) separates
the public PostScript interface, the published parametric construction
and the project's own interpolation and test conventions. The master,
two descriptors and test encoding were created for this project. No
vendor font, decoder, firmware or initialization code is included.

## Following a decision from the reference to a test

The [Level 1 and 2 review](conformance/level12.md) shows how the binding
inventory can be derived again from the published PLRM. Run
`python3 scripts/reference_links.py --trace` to find the section, decision,
report, Java comment locations and test IDs for a matrix row. For example,
the [binary sequence report](conformance/object-sequences.md) connects
§3.14.2 to the shared object table in
[BinaryObjectReader](src/main/java/io/github/carstenartur/postscript/BinaryObjectReader.java)
and [synthetic array tests](src/test/java/io/github/carstenartur/postscript/BinaryTopLevelArrayTest.java).
The [implementation index](conformance/implementation.tsv) groups classes
by report. The comments identify the rules used to check the current
code. Some were added retrospectively. They do not reconstruct every
original development step or establish organizational separation.

## Rights and attribution

- [PLRM, third edition, §1.5, pp. 9–10](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=24)
  discusses interoperability and use of the command list. Preserve the
  [Adobe copyright notice](NOTICE) in source and packaged distributions.
  No Adobe manual or interpreter accompanies this implementation.
- The [system names](src/main/java/io/github/carstenartur/postscript/SystemNames.java)
  and [CFF identifiers](src/main/java/io/github/carstenartur/postscript/CffStandardStrings.java)
  are format identifiers with prescribed numeric positions. Check them
  against PLRM Appendix F and Adobe Technical Note 5176, Appendices A–C.
  The command-list provision does not grant blanket permission to copy
  tables, explanatory text, software or font programs.
- [HostGlyphs](src/main/java/io/github/carstenartur/postscript/HostGlyphs.java)
  records numeric bounding boxes from URW Base 35 AFM headers. The
  [reference comparison](benchmarks/ps600/README.md) relies on separately
  provided fonts, color data and input documents. Their respective terms
  apply independently of the project's MIT license.
- Adobe's [trademark guidelines, p. 12](https://www.adobe.com/cc-shared/assets/pdf/legal/documents/adobe-trademark-guidelines.pdf#page=12)
  distinguish truthful compatibility statements from product branding.
  The existing JavaPostScript name needs separate trademark review before
  a release decision. This record supplies no brand authorization or
  legal opinion. No Adobe endorsement or certification is claimed.

## Distribution boundary

The Java and browser interpreters run without Ghostscript. Optional native
benchmark harnesses link to libgs outside the distributed packages. Browser
builds include third-party runtime components. See the [package inventory
and distribution guide](docs/PUBLICATION.md) and [browser notices](browser/THIRD_PARTY_NOTICES.md).
