# Color spaces, component conversions and transfer

The original chroma probes cover 19 operators and 41 operator/level pairs
on the JVM and both TeaVM targets. They follow Adobe PLRM third edition
§§4.8, 7.1–7.3 and 8.2. The matrix records the applicable levels.

- Device probes check CMYK clipping, Gray and RGB conversion, HSB wrap,
  achromatic colors and real component types. Separate tests check the
  initial color, current space array, index rounding, signed CIE ranges,
  alternate spaces, no-ink tints and graphics state restoration.
- In explicit profiles, transfer, black generation and undercolor removal
  run ordinary PostScript procedures at 257 input points. Calls resolve
  user names and honor execute-only and no-access references. The stored
  curves interpolate between samples. Transfer is applied at paint time.
- The same job executes CIE decode and CRD encode and adaptation procedures.
  Type 1 rendering dictionaries in explicit profiles require WhitePoint
  and TransformPQR. The default dictionary is stable and read-only.
  Matching source and destination points bypass adaptation. Existing CIE
  probes now supply an identity adaptation and retain their pixel targets.
- Calculator tint functions can retain named ink metadata. A dynamic
  procedure requiring interpreter evaluation produces the alternate
  appearance. This path does not preserve a native spot plate on export.
  The compatibility profile retains its calculator and preview behavior.

Ghostscript 10.05.1 agreed on 59 of 65 new Level 3 predicates. Six
differences remain visible in the external comparison. These concern
currentcmykcolor for a CIE space, inaccessible space and decode arrays,
gray conversion of a named tint, signed undercolor removal and black
generation. Device-specific color matching, complete CRD validation,
physical screens and arbitrary colorant hardware are outside this review.
