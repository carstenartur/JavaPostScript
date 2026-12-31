# Page output and device settings

Original `pageops.` predicates and rendered samples cover PLRM third
edition §§6.1, 6.2 and 8.2. The JVM also compares collected and streamed
pages, including copies, callbacks and suppression.

- Explicit profiles initialize #copies in userdict. NumCopies overrides
  the dictionary stack unless it is null. The host limits output to
  100 copies per call. Copypage retains marks in Levels 1 and 2, clears
  them after transmission in Level 3 and preserves graphics parameters.
  Erasepage clears marks regardless of the current clip.
- ImagingBBox is saved as four independent coordinates or null. It
  survives unrelated device requests and follows the graphics state.
  It is a declaration of expected marks, not a clipping path.
- Margins are expressed in device pixels. PageOffset is in points.
  Both affect the default matrix. On this host increasing device y
  points down. The device reports the configured raster resolution
  or 72 dpi for the point-based vector model.
- In explicit profiles a different requested resolution raises
  configurationerror unless policy 1 ignores it. The compatibility
  profile continues to accept positive resolution hints. Jobs cannot
  change host output dimensions or allocate a larger raster this way.
  Physical trays, stock matching, and persistent printer settings
  are outside this review.

Eight new external comparisons differ. The copy predicate tests independent
PageSize snapshots, which the language allows devices to share. Policy,
unsupported-resolution and duplex depend on device capabilities. The
remaining cases check error behavior for reversed, short or inaccessible
ImagingBBox arrays and nonnumeric Margins. Existing callback comparisons
are listed separately in the main review.
