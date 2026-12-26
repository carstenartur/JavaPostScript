# Provenance
This initial implementation is independently authored from general PostScript language semantics, without copying historical iText, Sun or Ghostscript source. The intended normative reference is Adobe's PostScript Language Reference, third edition. No formal organizational clean-room separation or full specification audit has yet been performed. Future contributions must document provenance. Ghostscript may be used for black-box comparison only.


## Reference boundary

Language behavior and table indices follow the Adobe PostScript Language
Reference, third edition, and Adobe Technical Note 5014. The project uses
synthetic inputs and compares observable results with Ghostscript. During
the CID work the installed Ghostscript initialization files were inspected
to cross-check StartData and subroutine handling. No Ghostscript source is
included in the runtime. This is a provenance disclosure, not a claim of
formal clean-room separation. Future comparisons should use public
specifications and black-box tests only.
