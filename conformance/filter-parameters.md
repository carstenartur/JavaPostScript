# Filter parameters and malformed input

The filter review uses Adobe PLRM third edition §3.13, Appendix A.1,
Tables 3.17–3.24, and ITU-T T.81 Annexes A, B, C and F. The shared
programs are original MIT fixtures. The 47 Level 2 cases and 76 Level 3
cases listed in [reviews.tsv](reviews.tsv) run in the compiled and
streaming interpreter, JavaScript and Wasm GC. The host supplies the
portable codec. An embedding that omits an optional codec cannot decode
its data.

## Compression, streams and encoders

- [Stream construction](stream-filters.md) covers strings, procedures,
  chained input, end markers, access and close behavior. Level 3 adds
  replay, reset, seek, parameter chains and restore of a reusable stream.
- [Runtime limits](runtime-boundaries.md) describe encoder availability,
  exact ASCII and RunLength bytes, close and flush behavior and inactive
  predictors. LZW tests exercise both EarlyChange values, the transition
  between code widths, packed color rows and nondefault input packing.
  Level 2 rejects PNG prediction. Level 3 tests PNG row selection and
  independent zlib inflation. Incomplete rows and out-of-range filter
  selectors fail during replay. TIFF prediction reconstructs components
  before packing the result.
- Fax tests include one- and two-dimensional rows, mixed encoding, Group 4
  output, end-of-line behavior and an invalid column count. The caller
  must stay within the codec limits in the [user guide](../docs/USER_GUIDE.md).

## JPEG

DctParameters parses both directions without changing the source dictionary.
DctTables inspects frame, scan and table selectors before the first scan.
In an abbreviated baseline stream the identifiers in the frame and scan
select the missing definitions. Embedded definitions take precedence.
The complete input, including inserted definitions, must fit the host
source limit. A dictionary cannot substitute for a missing frame or scan.
This adapter supplies missing tables for the initial scan. It does not
synthesize later changes to the table set during a progressive stream.

The synthetic grayscale vector uses quantization selector 3 and both
Huffman selectors 1. Its one-bit codes mean zero DC difference and end
of block. The expected output is the level shift value 128. A second
case uses a self-contained frame with an intentionally different external
table. Parameter tests include malformed Huffman counts, short and
unreadable tables, invalid sample sizes, scale type and transform range.
A Level 3 reusable stream seeks back to the first decoded pixel.

TwoComponentJpeg handles 8-bit sequential Huffman data, with two raw
components and no color conversion. It reads a single interleaved scan
or two separate scans. Sampling factors can range from one through four
with up to ten blocks per interleaved MCU. Sample selection uses pixel
centers. Each restart clears the prediction state. The portable memory
budget accounts for output and decoder workspace. The tests include
reversed scan order, subsampling, restart order, truncated data, failed
allocation and an independent comparison with ImageIO. The shared pair
vector decodes nine pixels separated into two restart intervals.

Twelve-bit, arithmetic, lossless and differential JPEG are outside this
implementation. Progressive support for one, three or four components
is a separate extension. Different chroma interpolation and transform
rounding can change reconstructed samples.

Of the twelve new Level 3 table predicates, the external Ghostscript
process agreed on four, including the two-component result. It rejected
the two abbreviated stream cases and differed on six error policies.
The positive reconstruction tests use known component values. Agreement
with another implementation is recorded separately from these checks.
