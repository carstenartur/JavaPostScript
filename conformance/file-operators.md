# File and stream operators

The original `fileops.` predicates exercise the file contracts in PLRM
third edition §§3.8, 3.13 and 8.2. The same source runs with a fresh
scratch store on each invocation, including the JavaScript and Wasm GC
renderers. Only %ram%0, %ram%1 and %stdout are writable. No user files,
OS paths or external programs are available to these PostScript jobs.

- Reads cover EOF, partial buffers, substring aliasing, hex separators,
  line endings and token scanning. Decoding filters have separate cases.
- Writes reduce integers modulo 256 and preserve the byte order of strings.
  Named files and their aliases share position and close state. Tests
  include update, append, seek, flush, reset, rename, delete and enumeration.
- Status queries use a single synchronized length lookup. Unmounting RAM
  hides named data from new opens, enumeration and metadata queries.
  Standard streams remain subject to the original host permissions.
- The private stdout accepts binary responses. Exact bytes are checked
  separately on the JVM. A successful portable print or flush probe alone
  cannot establish delivery to a physical device.

The external comparison differs on `status.mounted`, `flushfile.filter`
and `printobject.cycle`. The RAM mount is a host policy. The latter two
cases expect a decoding filter to close at EOF and cyclic output to raise
limitcheck in explicit language profiles. Arbitrary filter seeking,
physical devices and concurrent update guarantees remain outside this review.
