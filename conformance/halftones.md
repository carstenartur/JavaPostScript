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
  stack effect and the signed unit interval. The interpreter bounds sampling
  to a 64 by 64 cell. Procedure screens remain continuous tone on output.
- Types 3 and 4 and threshold-only type 5 dictionaries preserve thresholds
  for native plates. Type 4 maps red, green, blue and gray to cyan,
  magenta, yellow and the fallback. InkPlateRenderer uses the named screen
  or the fallback. OutputExtensionsTest checks opposing plate decisions for
  identical tints, native CMYK and overprint versus knockout.
  Composite PDF uses the fallback threshold as a single type 6 stream.
  Ghostscript 10.05.1 failed to render a type 5 PDF dictionary containing
  multiple type 6 streams in the independent round-trip test. Per-plate
  screening is available through InkPlateRenderer.
- Physical screen angles, mixed spot/threshold output, transfer overrides
  inside halftones and file-backed or proprietary types are outside this review.
  The portable composite preview remains continuous tone. Overprint mode
  extensions remain confined to the compatibility profile.

Ghostscript 10.05.1 agreed on 43 of 46 new Level 3 predicates. The differences
are currentcolorscreen after type 1 installation, missing Default in type 5
and a nonnumeric BlueHeight in type 4. The project keeps the PLRM query
form and checks each supplied component independently of the output device.
