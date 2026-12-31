# System identity and clocks

Original `sysinfo.` programs exercise the system dictionary entries in PLRM
third edition §8.2. The selected language profile determines visibility.

- Product and version are read-only global strings. Revision and serialnumber
  use zero for this virtual device. The serial number conveys no machine
  identifier. Languagelevel reports the selected explicit level from Level 2.
- Statusdict is a writable local dictionary shared by references within a
  job. Local changes follow save and restore. The processcolors procedure
  reports three components for the RGB preview. This product-specific
  value differs in the Ghostscript 10.05.1 comparison.
- Realtime uses a common monotonic clock origin. Usertime measures elapsed
  milliseconds since initialization of the current single-context job.
  Host pauses can contribute to elapsed time. Neither clock promises CPU
  accounting or calendar time. Both wrap at the signed 32-bit boundary.
