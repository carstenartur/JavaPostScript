# PostScript conformance target for version 1.0

**Version 1.0 aims for complete PostScript LanguageLevel 1, 2 and 3
conformance on the JVM, JavaScript and Wasm GC.** This is a release criterion.
The current experimental version still implements a subset. See the
[behavior and limitations](../docs/CONFORMANCE.md).

The normative reference for this project is the [Adobe PostScript Language
Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
including the earlier behavior documented in Appendix A. Use the cited
format specifications for embedded data. No Adobe certification is implied.

## Read the matrix

Run `python3 scripts/audit-plrm.py --matrix` from the repository root.
Each row identifies one requirement in one level. The output expands
[operator and procedure ownership](../docs/language-levels.tsv) and the
[behavior checklist](features.tsv) across levels. For example, the same
operator name can require different results in two profiles. The two
StartData procedures have separate owners. Extensions with no assigned
base level stay in the inventory and outside the standard profile.

The checklist groups behaviors for review. A row is a starting point for
testing all operands, returned values, side effects, errors and limits
described in the referenced section. A registered name or passing example
cannot establish that all these variants work. Appendix A.1 makes the
Level 3 output filters other than NullEncode optional. Device capabilities
must be reported accurately. A host that lacks a trapping engine still
needs the applicable language interface. Host restrictions on files and
execution continue to apply in every mode.

## Release decision

- Run `python3 scripts/audit-plrm.py --require-1-0` to check readiness.
  An open requirement blocks a stable 1.0 release. Ordinary development
  checks validate inventory integrity without asserting completion.
- Record each reviewed row in [reviews.tsv](reviews.tsv) with the exact
  matrix identifier and level. Link a repository-relative Markdown report
  describing the positive, negative and boundary cases, the results on
  all three targets and any independent comparison. Mark a binding
  verified in the registry only after reviewing its complete semantics.
- Every device or optional row needs either verification or a reviewed
  explanation of why the capability is unavailable. A missing mandatory
  behavior cannot be waived. The reference inventory itself needs human
  review for omissions before release.
- Keep a visible record of deviations and runtime limits. Test representative
  documents and record resolution, sampling and tolerances separately from
  language tests. A visual match alone cannot close a language requirement.

All original tests and tooling in this directory use the project's
[MIT license](../LICENSE). Follow [CLEANROOM.md](../CLEANROOM.md) for
independently authored inputs and external comparison processes.
