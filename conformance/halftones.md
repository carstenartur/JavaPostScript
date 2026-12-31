# Screens, halftones and overprint

PLRM third edition §§7.4 and 8.2 provide the semantics for the original
halftones probes. These cover eight operators and 18 level-specific rows.

- A single procedure screen repeats across four components. Four independent
  screens retain red, green, blue and gray order. The gray channel supplies
  currentscreen. The corresponding currenthalftone dictionary has type 1 or 2.
- A dictionary installation makes both screen queries return a dictionary in
  the spot position. Only currentscreen with type 1 uses the supplied frequency
  and angle. For type 1, setscreen updates a writable dictionary and copies a
  read-only one. Dictionary-form setcolorscreen uses the gray operands.
- Explicit levels execute spot procedures on the job stack, checking access,
  stack effect and the signed unit interval. Compatibility jobs retain
  their original procedure evaluation and continuous-tone output.
- At explicit levels, types 1 and 2, types 3 and 4 and mixed type 5
  dictionaries supply threshold arrays for native plates. Type 4 maps red, green, blue and gray to cyan,
  magenta, yellow and the fallback. InkPlateRenderer uses the named screen
  or the fallback. OutputExtensionsTest checks opposing plate decisions for
  identical tints, native CMYK and overprint versus knockout.
  Composite PDF uses the fallback threshold as a single type 6 stream.
  Ghostscript 10.05.1 failed to render a type 5 PDF dictionary containing
  multiple type 6 streams in the independent round-trip test. Per-plate
  screening is available through InkPlateRenderer.
- Proprietary types 9 and 100 remain unsupported.
  The portable composite preview remains continuous tone. Overprint mode
  extensions remain confined to the compatibility profile.

Ghostscript 10.05.1 agreed on 43 of 46 new Level 3 predicates. The differences
are currentcolorscreen after type 1 installation, missing Default in type 5
and a nonnumeric BlueHeight in type 4. The project keeps the PLRM query
form and checks each supplied component independently of the output device.

[Output pipeline tests](output-pipeline.md) cover the type 1, 3 and 5
transfer overrides on the continuous-tone preview and a repeating
threshold across translated CMYK plate marks.

## Ordinary screens

The original `lattice.` programs and OutputDeviceTest cover the
Level 1 setscreen interface. SpotScreen converts the requested frequency
at the job's raster resolution (72 dpi by default) and angle into an
integer cell vector. The perpendicular vector supplies the other axis.
One screen period contains each distinct projected pixel centre at least
once. The interpreter samples a repeated phase once and ranks all phases
by spot value. Larger values print at lower ink coverage. Equal values
use the stable row-major order of their first occurrence. The cell side
is limited to 64 requested pixels and the repeat period to 256 pixels.
Excessive cells raise a catchable limitcheck. Device resolution must
match the plate renderer's scale for physical frequency to agree.

At all three levels tests inspect the four quarter turns in the actual
drawing thresholds and compare the number of callback executions for a
square and an oblique screen. A Level 1 job carries its thresholds in
the drawing and PDF output. Native CMYK plates require Level 2 or 3.
For those levels the tests also check the achieved frequency and angle
of a type 1 dictionary, the four component orders before and after a
type 2 round trip, and the 45-degree pattern of a type 5 Cyan screen
across a translation with a distinct type 3 default for Magenta.

## Accurate screens

Adobe PLRM third edition §§7.4.4, 7.4.6 and C.2 distinguish ordinary
screen installation from deferred sampling. A type 1 or 2 dictionary
requests it with AccurateScreens. On setscreen and setcolorscreen,
the AccurateScreens user parameter controls subsequent procedure
installations. The parameter is initially false, participates in
save/restore and is independent of the graphics state.

The implementation searches periods from 1 to 256 pixels for the closest
pair of horizontal and vertical frequency components on a square raster.
The requested cell side must fit within 64 device pixels. Frequencies
above one cycle per pixel are capped before fitting. ActualFrequency
and ActualAngle are written at installation. The interpreter runs the
spot procedure on first use and retains one immutable tile for each
installed screen, shared across gsave/grestore. Replacing an unused
screen discards its pending callback. A recursive paint from the same
spot procedure raises undefinedresult. Sampling and callbacks consume
the job budget. No procedure or interpreter state escapes into a page.

The original precision programs cover replacing a screen, deferred
errors, restoration, four-component and mixed installations. At 600 dpi
OutputDeviceTest checks a frequency of 93.75 lines per inch with cosine
4/5 and sine 3/5. Each 32-pixel period therefore advances four cycles
along one axis and three along the other. The test compares all 1,024
threshold decisions against this independently computed phase.

## Threshold files and gray levels

PLRM [§7.4.5](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=503)
defines the threshold as a gray value. A bilevel pixel prints when its
gray value is strictly below the threshold, with zero treated as one.
The explicit language profiles use this convention. The compatibility
profile and the original three- and four-argument Threshold constructors
keep the older ink-density comparison. OutputDeviceTest compares samples
0, 0x8080, 0x8081 and 0xFFFF on a plate of gray value 128. For a 16-bit
threshold the least corresponding 8-bit gray level is the sample divided
by 257 and rounded up. This preserves the strict comparison at all 256
levels represented by this device.

Level 3 adds types 6, 10 and 16 to the reported HalftoneType instances.
Type 6 reads a rectangle of bytes. Type 10 reads a pair of squares from
a string or file. Type 16 reads one or two rectangles of big-endian
16-bit samples. FileHalftone computes translations for the two rectangles
and expands one rectangular repeat of the resulting screen. The input
limit is one million bytes and the expanded two-rectangle repeat is
bounded to 65,536 pixels. Both also obey the job budget.

An original file supplies the requested byte count at installation.
The returned dictionary has a separate circular replay stream with the
original access level, always no-access for type 16. Reinstalling from a
partially read replay stream retains the original phase. The shared
threshold cases check short data, wrong types, visibility by level,
missing dimensions, access, nested type 5 and repeated reads. Type 9
and 100 require proprietary device support. The virtual device does
not advertise them. Optional four-cell aggregation remains unavailable.

## Native plate transfer and review scope

The Level 2 review covers ordinary and accurate procedure screens and
types 1 through 5. The Level 3 review adds file-backed and angled
thresholds and named DeviceN screens. Both reviews concern the virtual
device and its documented limits. The reference is PLRM third edition
[§7.3](https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf#page=493)
and §§7.4.4–7.4.7.

ToneMapping retains one sampled curve for each named component. The
interpreter subtracts the tint from one, applies the curve, then stores
the complementary ink coverage for plate rendering. This conversion
precedes the threshold decision. The corresponding requested red,
green, blue and gray functions supply the user defaults for cyan,
magenta, yellow and black. A type 5 screen uses Default for omitted
colorants. An explicit primary component with no TransferFunction
inherits its user curve. Changing that curve after installation affects
only the components entitled to inherit it.

OutputDeviceTest checks a cyan inversion, a magenta component without
an override and a black fallback at two tints, independently for a
vector fill and a sampled CMYK image. It also checks separately
controlled Silver and Gold inks, a single Separation, the currentcolor
round trip, gsave/grestore, and all four type 4 thresholds. The plate
adapter still requires explicit native ink data. Arbitrary host color
conversions cannot be reversed to reconstruct the original colorants.
