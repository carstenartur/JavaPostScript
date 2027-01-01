# System identity and clocks

Original `sysinfo.` programs exercise the system dictionary entries in PLRM
third edition §8.2. The selected language profile determines visibility.

- Product and version are read-only global strings. The Maven version X.Y.Z
  supplies `version` (X.Y) and `revision` (Z). The compatibility extension
  `productversion` preserves the full version including any suffix.
  `languagelevel` reports the explicit level from Level 2. Compatibility
  reports 3. Use `/languagelevel where { pop languagelevel } { 1 } ifelse`
  for a portable query.
- The host chooses the printer name and nonnegative serial number. The
  defaults are JavaPostScript and 0. No machine identifier is collected.
- `(%Calendar%) currentdevparams` samples the job start instant. UTC is
  the default. The optional fixed offset in minutes has no daylight saving
  rules. A debugger session preserves the instant across backward seeks.
- Statusdict is a writable local dictionary shared by references within a
  job. Local changes follow save and restore. The processcolors procedure
  reports three components for the RGB preview. This product-specific
  value differs in the Ghostscript 10.05.1 comparison.
- Realtime uses a common monotonic clock origin. Usertime measures elapsed
  milliseconds since initialization of the current single-context job.
  Host pauses can contribute to elapsed time. Neither clock promises CPU
  accounting or calendar time. Both wrap at the signed 32-bit boundary.
