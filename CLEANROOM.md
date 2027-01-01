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

## Distribution boundary

The Java and browser interpreters run without Ghostscript. Optional native
benchmark harnesses link to libgs outside the distributed packages. Browser
builds include third-party runtime components. See the [package inventory
and distribution guide](docs/PUBLICATION.md) and [browser notices](browser/THIRD_PARTY_NOTICES.md).
