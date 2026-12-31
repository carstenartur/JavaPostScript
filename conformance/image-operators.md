# Image, mask and color planes

The original rasterops tests cover image and imagemask at Levels 1–3
and colorimage at Levels 2–3. The references are Adobe PLRM third edition
§§4.10.1–4.10.6 and 8.2. The same programs run on the JVM and both TeaVM
targets. Pixel checks complement the predicate and error tests.

- Explicit Level 1 requires procedures and accepts 1, 2, 4 and 8 bits per
  component. Levels 2 and 3 add 12-bit samples, strings, readable files
  and dictionaries. Required dictionary keys are checked before use.
- Direct strings repeat. Empty procedure results and file EOF terminate
  input. Complete rows retain their original placement and incomplete
  trailing rows may be omitted. This also applies to masked color data.
  Missing separate mask bytes are transparent under either polarity.
- Planes use the same source type and equal string lengths. Component
  callbacks run in order even for 12-bit samples that cross a buffer
  boundary. Row padding is discarded. Stencil tests exercise both
  polarities and the Level 1 glyph test supplies a procedure.
- The default compatibility mode retains the 16-bit input extension
  and its historical length checks. The output raster has 8-bit channels.
  Independent mask dimensions and interpolation remain constrained by
  the common-grid and job budgets described in the user guide.

Ghostscript 10.05.1 agrees on 21 of the 24 new Level 3 predicates. The
differences are image.access (an inaccessible procedure), image.extended
(the 16-bit extension) and colorimage.chunks (unequal procedure results).
The separate graphics tests check decoded pixels, including short files,
repeated strings, channel order and ImageTypes 3 and 4. These reviews
do not establish full device color or interpolation conformance.
