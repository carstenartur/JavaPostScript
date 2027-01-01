# Chameleon and Type 14

The stock interpreter and the browser build leave Type 14 unavailable.
A Java host can supply a reader for a known product using
`Interpreter.withChameleonDecoder`. The interpreter then handles the two
FontSets, computes the outlines and advances and exposes the resulting
fonts to a Level 3 job. The repository contains no Adobe binary reader,
ROM data or commercial fonts. The two Level 3 format checks remain open.

## Public evidence and implementation choices

* [PLRM, third edition, §5.8.1](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=357)
  describes a product-specific master and the descriptors selecting the
  faces. The [StartData entry](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=708)
  describes the byte count, the master name for a descriptor set and the
  resource registration. [Section 5.9.3](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=365)
  gives the execution environment for replacement CharStrings.
* [Adobe Technical Note 5609](https://adobe-type-tools.github.io/font-tech-notes/pdfs/TN5609.PS3_Fonts.pdf#page=5)
  describes a printer configuration with a shared master for 112 of 136
  faces. Similar widths in a host font leave outlines and hinting uncertain.
* Adobe explicitly links Chameleon to the Brock and Applegate design in
  [US 6,760,029](https://patents.google.com/patent/US6760029B1/en).
  [US 5,664,086, figures 21–29](https://patents.google.com/patent/US5664086A)
  describes a possible table organization, local design parameters, point
  displacements, outline reconstruction and individual metric overrides.
  It leaves field widths, byte order, flags and table placement in the two
  shipped PostScript resources unresolved. The optional contour cleanup
  step is also underspecified.
* [IBM S544-5344, pp. 22–23](https://public.dhe.ibm.com/printers/manuals/npref/s5445344.pdf#page=32)
  lists AdobeRomanMaster, AdobeRomanDescriptors and CFFRoman27 on the IP 20
  and IP 32. Resource names alone cannot identify a binary format.

The following conventions belong to this implementation. A master uses
1,000 units per em and up to 256 axes. A glyph selects zero-based axes in
local order. For an anchored control point the generator adds each offset
multiplied by the corresponding design value. The displacement of an
unmarked point is interpolated linearly by point index between adjacent
anchors, wrapping within that contour. A single anchor moves the whole
contour. With no anchors the contour keeps its base coordinates. The
origin translates the outline and the advance is a separate vector.
Contours may mix lines and cubic Bézier segments. Bounds include control
points. Output is unhinted. A descriptor can substitute a shape and
override a horizontal width. Pair kerning and a product-specific contour
cleanup pass are outside the generator.

## Java integration

A host can evaluate an already decoded design without the PostScript VM.

```java
var face = new ChameleonFont(master, descriptor);
int index = face.glyphNames().indexOf("A");
if (index >= 0) {
    var glyph = face.glyph(index, true, tick);
    draw(glyph.path(), glyph.advance());
}
```

Here `tick` is the caller's work-budget callback and `draw` belongs to the
host. For a PostScript input stream the equivalent entry point is
`new Interpreter(limit).withLanguageLevel(LanguageLevel.LEVEL_3).withChameleonDecoder(reader).renderStreaming(input)`.
A trusted reader implements [ChameleonDecoder](../src/main/java/io/github/carstenartur/postscript/ChameleonDecoder.java).
It must validate the exact variant it understands, bound allocations and
charge work before returning normalized data. The reader is shared by
interpreter configurations. Each job resolves its own resources.

The parser reserves first byte 1 for the existing CFF1 reader. Failed
CFF1 parsing never invokes a second reader. A different leading byte can
reach the configured master reader. An explicit third operand selects
the descriptor path and identifies a master in the current VM scope.
The descriptor must agree with the resolved master's identity and axis
count. The loader prepares at most 256 descriptors and 65,535 glyphs per
set. It validates all faces before publishing the set. Each font exposes
an encoding, a matrix, bounds and integer CharStrings indices. Index zero
addresses .notdef. The backing program survives re-encoding. Copied
CharStrings can also contain replacement procedures.

## Reproducible tests

```sh
mvn -B -Dtest=ChameleonFontTest,ChameleonIntegrationTest,FontSetInitTest test
python3 scripts/test_chameleon_probe.py
```

[ChameleonFixtures](../src/test/java/io/github/carstenartur/postscript/ChameleonFixtures.java)
contains original wedge and bowl designs. [ChameleonFontTest](../src/test/java/io/github/carstenartur/postscript/ChameleonFontTest.java)
checks their geometry, design maps, substitutions, metric changes,
interpolation, malformed inputs and interruption.
[ChameleonIntegrationTest](../src/test/java/io/github/carstenartur/postscript/ChameleonIntegrationTest.java)
defines a four-byte test encoding for each resource **only in test code**.
The first block varies the base advance. The second supplies two weights.
With advance 600 and weights 51/255 and 204/255 the expected advances
are 640 and 760. The tests also exercise mixed procedural and indexed
glyphs, copied outline protection, resource visibility across restore,
truncation, mismatched masters and a failure in the second face.
A 600 dpi check compares both synthetic glyphs pixel for pixel with
separately specified PostScript lines and curves.

## Checking a device

[The resident-font probe](../examples/chameleon-resources.ps) creates one
page using public resource queries. It checks the IBM keys, the advertised
FontType and a sample of twelve fonts. Use a raw PostScript channel to the
intended interpreter. The results identify candidate devices for further
testing. A resource listing provides no binary data. Ghostscript 10.05.1
reports FontSetInit while declining Type 14, a useful negative control.

## Testing an authorized product sample

The following command creates a private, single-page PostScript file from
two raw blocks. Use a new destination outside the checkout. The result
contains both input files. Keep the sample, job and outputs private unless
their licenses explicitly allow distribution.

```sh
python3 scripts/chameleon-probe.py master.bin descriptors.bin ProbeFace /private/path/check.ps --code 65
```

Supply the expected font name and an encoded byte that selects a visible
glyph. The command only writes a file. Use trusted inputs and a compatible
interpreter through a binary-safe channel. Record the product, version,
input hashes, device settings, emitted name, glyph selector, width and
page. Check the completion marker. The probe rejects pre-existing
resource keys and an already available face to rule out substitution.
Some devices restrict access to their built-in names. In that case the
job cannot establish an independent successful import.

A positive test requires a lawfully usable pair accepted by an independent
Type 14 implementation and matching observations for the same pair in
JavaPostScript. [Ghostscript](https://ghostscript.readthedocs.io/en/master/Fonts.html)
does not implement Type 14. The general 600 dpi corpus checks existing
rendering behavior separately.
