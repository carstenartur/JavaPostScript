# LanguageLevel 1 and 2 technical review

The project inventory agrees with the 229 Level 1 bindings and 113 Level 2
additions derived from the [Adobe PostScript Language Reference, third
edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf) (PLRM).
This result covers the explicit language profiles. It establishes neither
full behavior for every operand and error nor compatibility with a specific
printer. The [independent human review](remaining.md) stays open at both
levels. A technical check cannot grant certification or close that gate.

## How to reproduce the comparison

Run from the repository root with Python 3.10 or later. These commands
work offline using only the standard library.

```sh
python3 scripts/audit_level12.py
python3 scripts/test_audit_level12.py
python3 scripts/audit_level12.py --evidence > /tmp/level12-evidence.tsv
```

The [audit](../scripts/audit_level12.py) compares a fixed
[reference index](level12-bindings.tsv) with the
[project inventory](../docs/language-levels.tsv), then joins the existing
[review matrix](README.md#read-the-matrix) and [programs](../src/browser/test/programs.tsv).
The evidence output gives one row per requirement and level. For a binding,
`page_or_section` is the printed page of its §8.2 entry. For a feature,
it identifies its section. Test counts group only the program IDs linked
to that row. The same program can appear in several rows. The commands
check metadata and report existing decisions without executing PostScript.

To reconstruct the reference data independently of the project inventory,
use a locally obtained copy of the linked edition and Poppler
(`pdftohtml`, tested with 25.03.0).

```sh
python3 scripts/audit_level12.py --pdf /path/to/PLRM.pdf
```

The PDF SHA-256 is `6b29e79e4ab64aaa61a3fb27a0f36838c01f2530362873ac316bdb493a1bab6b`.
The extractor checks this identity before reading the layout, uses PDF
page numbers 14 above the printed numbers, selects columns and heading
fonts, and normalizes ligatures. It compares all resulting tuples to the
checked-in index. Different layouts or font metrics require fresh review.
The offline check pins the index digest with normalized line endings.
No manual, interpreter source, font or vendor test suite is distributed
with the review. See [NOTICE](../NOTICE) for command names and PLRM §1.5.

## From reference entries to bindings

| Reference | Result and treatment |
| --- | --- |
| [§8.1, pp. 508–523](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=522) | 391 summary occurrences, 343 unique names, plus 28 error names recorded separately. A repeated page in the index preserves another occurrence on that page. |
| [§8.2, pp. 524–723](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=538) | 412 distinct headings, including the errors and entries outside the summary. |
| [Appendix A.1, p. 726](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=740) | Remove 7 Level 3 summary names and 32 distinct Level 3 procedure names. Two ProcSets own a procedure named `StartData`. This leaves 373 headings. |
| §§3.7.7 and 8.2 | Keep 28 error handlers, optional `internaldict` (p. 614) and historical `exitserver` and `serverdict` (pp. 586, 657) outside the 342 standard bindings. |
| [Appendix A.2, pp. 732–735](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=746) | Attribute 113 additions to Level 2. Earlier products sometimes provided extensions such as color and composite fonts. These products do not define the baseline Level 1 profile. |

Of the 342 bindings, 336 appear in the summary. Level 1 adds `eexec`
(§8.2, p. 576) to its 228 summary names. Level 2 adds 108 summary names
and the aliases `currentshared`, `setshared`, `scheck`, `shareddict` and
`SharedFontDirectory`. The project supplies seven names via dictionary
entries. These are `$error`, `errordict`,
`StandardEncoding`, `GlobalFontDirectory`, `UserObjects`, `shareddict` and
`SharedFontDirectory`. This classification records how the value
is installed. For example, `StandardEncoding` is an array.

### Corrections and source limits

Two A.2 spellings conflict with the summary and detailed entries.
The comparison resolves `setcolortranfer` to `setcolortransfer`
(pp. 517, 666) and `UserObject` to `UserObjects` (pp. 514, 713).
The extractor records both substitutions explicitly.

[Appendix A.2.5, p. 735](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=749)
says the third edition incorporates corrections from Adobe Technical
Note 5085 for the **second** edition. It gives no itemized list. This
review used those incorporated corrections and did not verify each
revision of 5085 separately. No separately authenticated, comprehensive
third-edition errata list was located. A human reviewer still needs to
check applicable supplements and corrections, record their editions and
resolve any conflicts before signing off.

## Behavior and runtime evidence

| Explicit profile | Bindings | Feature rows | Verified in project matrix | Unavailable | Open |
| --- | ---: | ---: | ---: | ---: | ---: |
| Level 1 | 229 | 34 | 262 | 0 | 1 |
| Level 2, cumulative | 342 | 52 | 392 | 1 | 1 |

The [behavior crosswalk](level12-behaviors.tsv) covers every project
feature in these profiles and the 32 names repeated among 384 summary
occurrences. Its `levels` value `12` applies to both profiles. Each row
describes a review focus and representative shared programs, except the
human gate. For example, `copy` needs separate checks for stack operands,
composite storage, dictionary access and graphics state. The checker
detects missing rows, mismatched sections and examples absent from the
corresponding level review. The examples sample the variants. They do
not enumerate every condition in the detailed operator descriptions.
The feature list itself still requires a completeness review against
chapters 3–7 and the appendices.

[Level12ReferenceTest](../src/test/java/io/github/carstenartur/postscript/Level12ReferenceTest.java)
uses the independent index to exercise name visibility in both directions
across the Level 1 to 2 boundary, including the first definition that
creates `UserObjects`. It also probes executable handlers in `errordict`
for the 28 error names. Handler presence alone does not establish which
errors a profile must signal. Both checks run in the buffered and streaming
JVM paths.

[Appendix A.3](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=749)
highlights four compatibility differences. The first three have dedicated
tests in [LanguageLevelTest](../src/test/java/io/github/carstenartur/postscript/LanguageLevelTest.java).

* Scanning a parenthesized literal from a string in Level 1 preserves a
  view of the bytes and leaves escape sequences intact. Level 2 decodes
  the literal into separate storage.
* Dictionary `copy` propagates source access in Level 1. Level 2 preserves
  destination access. See `audit.level.copy` and `audit.level.copy23`.
* Both levels retain marks after `copypage` with their default page policy.
* Level 2 retains its standard encoders. Level 3 makes encoders other than
  `NullEncode` optional. With portable decoders installed, the new JVM test
  probes all 14 Level 2 filter resources in Table 3.6 and excludes the
  three later additions. Resource visibility alone cannot validate codec
  output. See the [filter behavior tests](filter-parameters.md).

The review also exposed a concrete Level 2 issue in binary object sequences.
Under §3.14.2 (pp. 166–167), an array can reference a top-level object
record. A two-record sequence representing 42 and an array referring to
that same integer used to raise `syntaxerror`.
[BinaryTopLevelArrayTest](../src/test/java/io/github/carstenartur/postscript/BinaryTopLevelArrayTest.java)
checks the corrected result, shared storage, cycles and invalid offsets
using original byte sequences.

For follow-up, 57 Level 1 and 82 Level 2 binding rows link no program
classified as `negative`. This count excludes JVM-only tests and cases
where a positive test handles an error internally. Some names have no
local failure condition. A reviewer should compare the applicable error
descriptions and side effects with each row before inferring any gap.
Physical hardware remains unavailable on the virtual Level 2 device.
[Type 14 evidence](chameleon.md) is a separate Level 3 concern.
