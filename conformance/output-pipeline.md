# Output devices and rendering

The tests use original PostScript programs and synthetic pixels under the
project MIT license. The reference is Adobe PLRM third edition §§6.1–6.4,
7.1–7.5 and 8.2. The decisions in [reviews.tsv](reviews.tsv) concern
the virtual device and the explicit language profiles. The shared
`intent.`, `deviceinfo.` and `curves.` fixtures run on the JVM and both
TeaVM targets. OutputDeviceTest additionally checks the JVM page model
and rendered pixels. External comparator differences are recorded separately.

## ColorRendering procedure set and rendering intent

The three procedures are looked up in the ColorRendering ProcSet. They
are not systemdict operators. GetPageDeviceName and GetHalftoneName each
leave one name, or /none for the anonymous configuration. A device name
can be cleared with null. String values are normalized to names. The
tests include named and unnamed screens, a device name with a space,
malformed values, unreadable strings and preservation of caller operands.
GetSubstituteCRD consumes one name or string and returns the name of the
built-in default dictionary. Empty, missing and invalid operands are
tested directly.

RenderingIntent first seeks the full resource key. An exact match
bypasses substitution. A miss passes the original operand to the active
substitution procedure and returns false with its result. Replacement
procedures are checked for a single name result, including a missing
result with an unrelated name beneath it. ColorRenderingProcedureTest
also checks the effect of restoring a saved configuration.

## Page transmission and device capabilities

For Levels 1–3, OutputDeviceTest renders a stroke, invokes copypage,
continues the current path, invokes showpage and finally transmits an
erased page. The drawing counts are 1, 2, 0 at Levels 1 and 2, and
1, 1, 0 at Level 3. The second stroke retains the seven-point width.
Collected and streamed pages must agree. Shared tests check the
BeginPage count, EndPage reason, suppressed output and error returns.
See also [page device settings](page-devices.md).

The Level 3 OutputDevice resource /JavaPostScript is a read-only global
dictionary. Its PageSize range describes positive dimensions up to the
host limit of 20,000 points on each axis. HWResolution lists the single
host resolution. Selecting a 100 × 200 point page leaves that inventory
unchanged. Separate jobs verify the 72 dpi vector and 600 dpi raster
configurations. Names and strings select the same device. The tests also
cover enumeration, inaccessible writes and unknown devices.

The two physical hardware rows are unavailable. This device has no
paper source, feed mechanism or physical duplexer. ManualFeed can be
ignored by policy but cannot silently appear in the device dictionary.
Duplex and Tumble describe the intended handling of a logical page,
which OutputExtensionsTest checks in PDF output. There is no physical
media result to verify.

## Trapping

The Level 3 Trapping procedure set accepts zone parameters separately
from page device configuration. Invalid combinations of valid and
invalid settings, including a nested out-of-range colorant override,
leave the previous settings in effect. ProcessTrappingTest measures
conflicting overlapping zones on the cyan plate. The later disabled
zone takes precedence only inside its own path. Other probes check
empty paths, restoration and page boundaries. See [separations](separations.md).

Full in-RIP marks are unavailable. The device declares no TrappingType
1001 resource and no TrappingDetailsType capability. The default policy
rejects a request for this engine. The JVM plate preview for native CMYK
vectors does not enable trapping on a physical device.

## Color conversion, rendering and transfer

The tests follow Gray/RGB round trips and primary luminance coefficients
at every level. Levels 2 and 3 add CMYK round trips, black generation,
signed undercolor removal and saturation. A native DeviceN output device
is unavailable. DeviceN input is handled separately by the color-space
operators.

At Levels 2 and 3, RenderingDictionary checks type 1 CRD matrices,
channel domains and encoder arrays at installation. RenderTable row
sizes are checked even for unsampled rows. Invalid installations preserve
the previous dictionary. Synthetic samples cover the unit-gamut edges,
unequal source and target white points, extended table input domains,
and three- and four-channel render tables. Matching reference points
bypass adaptation. An inverse is needed only for a non-identity adaptation.
See also ColorAdaptationTest and NestedColorSpaceTest.

Transfer tests include the identity default, clamped output, invalid
stack effects and the midpoint between two sampled inputs. The logical
gray value remains unchanged. Current transfer operators report the
requested functions even when a halftone overrides them for painting.
Types 1 and 3 can override all components. In type 5 the preview uses
the Red, Green, Blue or Gray subdictionary, with Default for omitted
channels. A named subdictionary without a transfer function inherits
the user's curve. A subsequent procedure screen clears the overrides.
The tests cover invalid installations, gsave/grestore and a composite
with differently mapped components. The curves.screen-native,
curves.screen-spot and curves.screen-callback cases verify procedure
type, access and return values on named channels outside RGB and Gray.
Failed installations preserve the old screen. The plate adapter requires
native ink data and does not infer CMYK from transferred RGB.

## Standalone page-device lifecycle

At Levels 2 and 3 a specific media policy overrides PolicyNotFound in
the same request. The virtual media selector accepts any positive page
size through 20,000 points and has no stock constraints. It rejects
larger sizes. Invalid requests leave the old device active. During a
successful switch EndPage on the old device precedes Install on the new
one. An error in Install prevents BeginPage. PageDeviceProcedureTest
checks deactivation, reactivation, ignored keys, policy reports, stack
effects and recursive callbacks.

The explicit renderJobStreaming entry point deactivates the final
device on normal EOF while the job's streams are still available.
OutputDeviceTest checks a suppressed page followed by additional marks
and a final two-copy transmission with an EndPage annotation. Empty
jobs and unfinished pages with the default EndPage emit no output.
A null device runs no callback. A malformed callback result raises an
error. Aborted jobs do not invoke any additional user procedures. The
existing renderPagesStreaming entry point retains its preview behavior.

## Pixel boundaries

PLRM §7.5 describes device-dependent scan conversion. The shared
`coverage.` cases compare the interior and exterior of a path fill, an
image and a clipped image with half-pixel edges in all three language
profiles. Level 1 does not expose a stroke adjustment switch.

OutputDeviceTest checks all 100 pixels of four synthetic pages with
both JVM preview modes. In top-down raster coordinates the filled
rectangle spans 2.5 through 7.5 on both axes. It contributes coverage to
six rows and columns. The image occupies five rows and columns, including
the low centre and excluding the high one. Clipping a larger image to
the rectangle covers the same 36 pixels as filling that rectangle. A
one-pixel stroke centred at 5 spans rows 4 and 5. The tests compare
coverage membership because the preview modes can differ in alpha at
the line ends. A separate case overlays a stroke on the clipped image
and checks both switch settings at Levels 2 and 3.

## Device limits and further coverage

- [Ordinary screens](halftones.md) cover the Level 1 interface and
  types 1–5 on the plate renderer. High-precision screens
  are tested at both levels. Level 3 file-backed screens are covered in the same report.
- [Raster clip coverage](raster-clip.md) now matches the half-pixel
  rectangle, including separate intersections of nested clip layers.
  Native clipping remains a fallback on highly complex paths. Exact
  agreement with all antialiased fill and stroke boundaries is open.
  [Stroke adjustment](graphics-features.md) now supports oblique segments
  and cubic paths with circular pens. The [affine pen checks](raster-clip.md#nonuniform-pens)
  exercise compound paths under a nonuniform transform.

### Executable name entries

Name-valued dictionary entries and ProcSet results accept both attributes
of a PostScript name. The built-in procedures return literal names.
Custom callbacks still have to return a name, even when a string with
the same spelling would be valid as an input. Ghostscript 10.05.1 differs
on the page and screen executable-name probes, executable fallback and
string-result rejection. Exact matching and protected input agree.
