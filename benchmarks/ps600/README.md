# First-page PS/EPS comparison at 600 dpi

This study measures a user converting one document per process to an
uncompressed RGB raster. It uses the JVM implementation behind the
portable preview API and Ghostscript as a separate executable. The
runner uses the project's MIT code and synthetic checks. No third-party
interpreter, documents, fonts or profiles are redistributed.

## Results on 1 January 2027

[Complete aggregates and checksums](results.json) · [Measured core and browser adapter](https://github.com/carstenartur/JavaPostScript/commit/127f4629198700c5f7657eef6da55ea68ff1ce06)

All **1,250 pairs passed** at 600 dpi across 10,095,711,354 pixels.
302 matched pixel for pixel. The other 948 passed both thresholds.
Mean page MAE was 0.0839%. Maximum MAE was 1.3591% and maximum
ink-relative error was 15.2154%. The quality checksum matched PR #316.

### One-off command latency with a cold process

Both programs start from scratch for each input. This measures the cost
of a standalone conversion including initialization and output. For
sustained work, use the [persistent process protocol](../PROCESS-SCOPES.md)
and report that result separately. No timing here estimates repeated
stepping in the debugger.

| Engine | Total CPU (s) | Median CPU (ms) | Median elapsed (ms) | P95 elapsed (ms) |
| --- | ---: | ---: | ---: | ---: |
| Ghostscript 10.05.1 | 515.6 | 283.3 | 371.1 | 1,619.4 |
| JavaPostScript on Zulu 25.0.5.1 | 3,890.3 | 2,527.6 | 2,916.9 | 8,555.2 |

The JVM process consumed 7.55 times the aggregate CPU of Ghostscript
for this workload. Each engine went first in 625 pairs. The median of
the paired CPU ratios was 8.90 when Ghostscript went first and
8.72 when the JVM went first. Total CPU is summed across cases.
Elapsed percentiles describe individual conversions. The P95 uses
nearest rank. Each pair was measured once on a shared Linux x86-64
host reporting AMD EPYC 9V74, with eight concurrent lanes. A separate
five-input setup check was excluded. The process lifetime includes
JVM startup and class loading. No inference about warm throughput or
interpreter-only speed follows from these timings.

### Regression check after the resource and binary reader changes

A separate run rendered all 1,250 first pages with the revised JVM
interpreter in five persistent workers. It reused the Ghostscript
rasters from the previous full validation. For every input, the dimensions,
absolute RGB error, reference ink and rendered ink matched the cold study.
The eleven-column checksum was
`fded1a28f4690aa64bf1b86545d51005334660e4dbf4e07f2cb660722420e3cf`.
The time measurements above apply only to the linked revision.

## Measured scope

The input set has 1,250 distinct SHA-256 values. It includes the earlier
[1,000-document sample](../real-documents.md) and 250 additional inputs
from the [portable comparison](../../docs/svg-comparison.md). The frozen
list includes 1,159 Debian examples and 91 arXiv figures from 121 archive
URLs in total. These are regression cases with known dimensions. Many
documents share a generator or source package. Results
do not establish language conformance, appearance of later pages, Adobe
Type 14 compatibility or performance in a persistent server.

Each measurement launches a new process for each engine. Both render
the first page with the same offset, physical size, pixel dimensions and
600 dpi resolution. Width and height in points are multiplied by 25/3
and rounded up. The JVM reads the source byte-for-byte through Latin-1
and prepends the origin translation when necessary. Ghostscript applies
the same translation before executing the source. Both write a P6 PPM.
No PNG compression, export fallback, cached reference rasters or
post-render alignment enters this comparison.

- The JVM uses 120 million interpreter steps, up to 192 rows per band,
  one active processor and a 768 MiB heap. The host supplies 35 URW OTF
  fonts and a 21⁴ CMYK-to-sRGB grid with relative colorimetric intent and
  black point compensation. The API returns packed colors over white.
- Ghostscript uses the local installation's fonts and color management,
  fixed media, one rendering thread, four-bit text and graphics
  antialiasing and the ppmraw device. Its address-space limit is
  1,000,000,000 bytes. A process address-space limit and a Java heap
  limit measure different resources.
- Both processes have a 90-second CPU limit, 150-second timeout and
  300,001,024-byte output file limit. Each worker handles one pair at
  a time. Both processes inherit the same logical CPU affinity. A fixed
  seed shuffles the cases. The engine starting each pair alternates
  within each worker and offsets by CPU number.
- Elapsed time spans process creation through exit. CPU time is the
  change in the worker's cumulative child user and system time. Both
  include isolation setup, startup, reading, rendering, writing and
  shutdown. Input checks, Python measurements of image error and report
  generation are outside the timed interval. OS caches are retained.
  Cold JVM startup and loading the host resources are charged per case.
  Timings include host contention and individual case variation.
- For each page, sum the absolute differences in the three 8-bit RGB
  channels. Divide by 765 times the pixel count and independently by
  the reference's sum of channel distances from white. Both outputs
  must contain ink. The inclusive thresholds are 2% and 20%,
  respectively. A zero error sum means identical RGB bytes. A pass
  within tolerance can still hide a local defect.
- The [report](report.py) recomputes these gates and the checksum of
  input identities, geometry, absolute errors and ink sums archived
  with [PR #316](https://github.com/carstenartur/JavaPostScript/pull/316).
  This checksum excludes timings. Equal aggregate error sums alone
  cannot establish identical pixels across runs.

## Reproduction

Use an isolated Linux test environment with no secrets or external
connectivity during execution. Treat PostScript as executable input.
The harness requires the Debian-style paths used below, Linux CPU
affinity, bubblewrap with user namespaces and seccomp support, libseccomp,
GNU timeout, prlimit, Ghostscript, JDK 25, Maven, Python 3.11 or later,
Pillow and NumPy. It starts each renderer in a separate bubblewrap
environment, clears the environment, denies socket creation and
connection, exposes one input read-only and writes to a private temporary
directory. No fallback to unconfined execution is provided.

Build from the repository root with JAVA_HOME set. The optional helper
compiles the JVM and browser entry point with the Maven-resolved
dependencies. Keep WORK and the local corpus outside the checkout.
Use new output directories. Account for two uncompressed RGB pages per
active worker and the memory required by each subprocess.

```sh
WORK=$(mktemp -d)
B=benchmarks/ps600
bash "$B/build.sh" "$WORK/build"
python3 "$B/test_runner.py"
mkdir -p "$WORK/corpus/inputs"
F=/usr/share/fonts/opentype/urw-base35
ICC=/usr/share/color/icc/ghostscript
python3 scripts/raster_fonts.py "$F" "$WORK/corpus/faces.bin"
python3 scripts/sample-cmyk.py "$ICC/default_cmyk.icc" "$ICC/srgb.icc" "$WORK/corpus/grid.bin" --grid 21
```

A self-contained one-document smoke test uses a black square.
The expected result is 300 × 300 pixels with no differences.

```sh
printf '%%!PS\n0 0 18 18 rectfill showpage\n' > "$WORK/square.ps"
sha=$(sha256sum "$WORK/square.ps" | cut -d' ' -f1)
mv "$WORK/square.ps" "$WORK/corpus/inputs/$sha"
printf 'inputs/%s 0 0 36 36\n' "$sha" > "$WORK/corpus/72.tsv"
python3 "$B/compare.py" "$WORK/corpus" "$WORK/build" "$JAVA_HOME" "$WORK/smoke" --smoke 1
python3 "$B/report.py" "$WORK/smoke/results.tsv"
```

The full run requires access to the frozen measurement corpus.
Replace the smoke-test manifest with the private 72.tsv and supply
the matching documents in inputs/. Each manifest row is a relative
path of the form `inputs/<lowercase SHA-256>`, followed by integer
`x y width height` in points, separated by single spaces and terminated
by LF. This file can be reconstructed from results.tsv in index order
using columns 2–6. The runner verifies every input and rejects duplicate
hashes. It also checks the exact manifest, packed font and CMYK table
hashes for a full run. Smoke runs check the input hashes and allow
different samples. Use eight logical CPUs to reproduce the measured
parallelism, or set --cores to a smaller available count and disclose it.

```sh
OPENBLAS_NUM_THREADS=1 python3 "$B/compare.py" "$WORK/corpus" "$WORK/build" "$JAVA_HOME" "$WORK/measured" --cores 8
python3 "$B/report.py" "$WORK/measured/results.tsv" --require-baseline
```

The private results.tsv holds one row per pair. Timings are in
nanoseconds. Worker files retain execution order in case a process stops.
A render failure, unexpected geometry, incomplete coverage or missed
threshold prevents a successful result. Report failures separately and
retain the original denominator. The baseline option additionally
rejects any changed quality checksum.
