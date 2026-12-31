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
- Deferred high-precision AccurateScreens, per-spot transfer overrides
  inside halftones and file-backed or proprietary types remain unsupported.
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
