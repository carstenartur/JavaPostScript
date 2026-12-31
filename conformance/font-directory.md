# Font directories, selection and glyph widths

This review follows the [Adobe PostScript Language Reference, third edition](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf),
§§3.7.2, 3.9, 5 and 8.2. The tests use original Type 3 programs and
the host's standard font names. No external font data is required.

- `FontDirectory` is a read-only dictionary in systemdict. A retained
  local reference reflects both global and local registrations. A local
  definition shadows a global entry until removal or VM restoration.
  In global allocation mode the system name denotes GlobalFontDirectory.
  A dictionary used as a font key retains its identity when its entries change.
- `undefinefont` (Levels 2 and 3) removes a local registration in local
  mode and both registrations in global mode. An absent key is harmless.
  An already selected font remains usable. The empty-stack test checks
  the error name because a delegated resource operator may report itself.
- `setfont` selects a registered dictionary, including a scaled or
  transformed font. A dictionary copy does not acquire registration.
  In explicit profiles, selecting an unregistered dictionary raises
  invalidfont. The compatibility profile retains legacy structural checks.
  `currentfont` returns the selected object. The tests cover the initial
  font, graphics and VM saves, identity, current point and failed selection.
- `setcharwidth` supplies both components of the advance in a Type 3
  builder without requesting caching. The tests exercise changing widths,
  rotation, signed and fractional coordinates, missing and mistyped
  operands, duplicate declarations and use outside a builder.

[FontDirectorySemanticsTest](../src/test/java/io/github/carstenartur/postscript/FontDirectorySemanticsTest.java)
adds compiled and streaming cases. These reviews cover the supported
font implementations. Font loading, validation of all font formats,
composite mapping and cache devices retain their own requirements.
