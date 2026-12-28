# EPS conversion comparison

This Linux benchmark calls JavaPostScript's Wasm GC adapter and the public
[WasmTex EPS converter 0.1.0](https://github.com/corca-ai/wasmtex/releases/tag/snapshot-29a859720813614a).
It measures EPS conversion alone, without LaTeX compilation, downloads, disk
I/O or raster validation in the timed interval. Both tools receive the same
original bytes, including any DOS wrapper. The separate WasmTex package uses
Stet 0.11.0 with the WasmTex project's patches. This script checks the GitHub
release archive digest, extracts runtime files into a temporary directory
and calls the published module API. No comparator code or fonts ship with
JavaPostScript. Neither converter is used as the other's reference.

The [results](RESULTS.md) separate the 30 passing cases with font mapping
from the historical baseline that lacked a Helvetica substitute.

## Run

Use the repository's pinned external EPS fixtures with 18 Cassandra logos,
10 VisiCut diagrams and 2 scientific plots. The input directory must contain
exactly those 30 EPS documents under `cassandra`, `visicut` and `science`.
Run only on this reviewed corpus in an isolated job. Both PostScript and
external binaries are executable inputs.

From the repository root with Node 24, Python 3.12, Pillow, curl, Ghostscript
and the built browser package available, use the commands below.

The control is the unmodified merge of PR 240. Prepare its build in an
empty directory. Generate a local RGB table from the same reference profiles
used for raster evaluation. No profiles are distributed. Both JavaPostScript
variants use the same local Nimbus Sans Regular OTF for the one unembedded
Helvetica request. This aligns the family with the Java2D mapping.
The separate [functional suite](../../integration/eps/README.md) holds
the engine fixed and compares Liberation Sans to Nimbus Sans. Results
from earlier measurements with Liberation Sans use a different font.
WasmTex uses its built-in handling. The warmed result includes any per-call
font work. Table generation is a one-time host operation outside the timer.
The report separates module initialization and the first warm call since
the original adapter defers its Wasm load until that call.

```sh
mkdir -p target/eps-baseline
git archive fc7487bb47bf9fd5097a8c6b06cd53fb3006c5e8 | tar -x -C target/eps-baseline
(cd target/eps-baseline && mvn -B -Pbrowser -DskipTests package && node browser/build.mjs --copy-only)
export POSTSCRIPT_SANS=/usr/share/fonts/opentype/urw-base35/NimbusSans-Regular.otf
icc=/usr/share/color/icc/ghostscript
time /usr/bin/python3 scripts/sample-cmyk.py "$icc/default_cmyk.icc" "$icc/default_rgb.icc" target/eps-colors.rgb
/usr/bin/python3 -m unittest discover -s benchmarks/eps-interop
/usr/bin/python3 benchmarks/eps-interop/compare.py target/eps-cases target/eps-comparison
```

The script records per-file digests, runtime versions, individual timings,
errors and raster measurements in `summary.json`. Read `compare.md` alongside
the counts of qualified conversions. The CI log prints the same tables.
A missing corpus, unusable oracle or zero jointly validated files fails the
run. A converter incompatibility is reported against the individual case.

## Same compute allowance

- The coordinator and all children inherit affinity to one allowed CPU.
  Each file starts a fresh process for A (WasmTex), B (JavaPostScript via the Wasm-only entry point) and C (baseline).
  Each side has a four-second total process CPU limit including loading,
  a six-second response deadline, a 256 MiB V8 old-space cap and a 512 MiB
  monitored process RSS cutoff. RSS monitoring samples the Linux high-water
  mark. It is not a hard allocation bound. Engine-specific interpreter
  limits remain active because their instruction counters are incompatible.
- Use one ABCCBA/BCAACB warmup block, then two measured blocks. That is four
  warmup and eight measured conversions per engine and input. There are no
  retries. A failed side stops for that input. Its unused budget expires.
- The worker measures process CPU and elapsed time around the public
  conversion call. The same worker reuses its runtime for all visits to one
  input. First-use setup happens before or during warmup, so these results
  describe warmed conversion. Process RSS includes runtime and host overhead.
- Report the median CPU time per file. Compare only files for which every
  distinct measured output from both engines passes the checks below. The
  geometric mean of the file ratios assigns equal weight to each matched
  file. Related logo variants are correlated. Interpret each family
  separately and avoid general performance claims from this small corpus.

## Fidelity screen

Ghostscript rasterizes each original PostScript program and each distinct
measured PDF to transparent RGBA at 144 dpi. For the reference only, read
the DOS section range, prefer the explicit high-resolution bounding box,
translate its origin to zero and fix the device size. The converter PDFs
must be one page, nonblank and within one pixel per dimension. Align at
the lower left without resizing.

For each pixel, compare alpha and the three RGB ink deficits from white
after compositing on white. The alpha error is the sum of absolute alpha
differences divided by the summed maximum alpha. The ink error is the sum
of largest channel differences divided by the summed strongest ink on
either side. White logos are observable through alpha and sparse traces
on opaque white charts through ink. Reject errors above 0.18 for alpha
or 0.35 for ink. These preset tolerances screen for substantial rendering
differences and accommodate rasterization noise. A pass is limited to this
sampling and does not establish exact vector, text or print fidelity.
