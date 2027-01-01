# Input envelopes and output formats

These references supplement the Adobe PostScript Language Reference (PLRM),
third edition, §§4.3–4.5, 6.1 and 7.5. They describe the interfaces used to
review the adapters. They do not imply that every format variant is supported.

- [Adobe EPSF 3.0](https://printtechnologies.org/standards/files/epsf_spec_v3_0.pdf),
  §§2.1 and 5.2. The bounding box uses default user coordinates. DOS binary
  offsets locate a byte range. Preview bytes are separate from the program.
- [PDF 1.7, ISO 32000-1:2008](https://opensource.adobe.com/dc-acrobat-sdk-docs/pdfstandards/PDF32000_2008.pdf),
  §§8.4–8.9 and 11.6. Path construction, image masks and transparency have
  separate output rules. ISO 19005-2:2011 §6 adds archival constraints.
  Validate the finished PDF/A document with the intended output profile.
- [PNG, second edition](https://www.w3.org/TR/2003/REC-PNG-20031110/),
  §§5, 10 and 11. The encoder chooses a palette only for exact samples.
  [RFC 1950 §2.2](https://www.rfc-editor.org/rfc/rfc1950#section-2.2) defines
  zlib framing. [RFC 1951 §3](https://www.rfc-editor.org/rfc/rfc1951#section-3)
  defines DEFLATE block layouts. Run selection is project-specific.
- [SVG 1.1, second edition](https://www.w3.org/TR/SVG11/), chapters 7, 8
  and 11. The portable page adapter carries transforms and paths across
  document formats. See the [separate SVG study](../docs/svg-comparison.md).

These are adapter references. They add no language conformance decisions.
