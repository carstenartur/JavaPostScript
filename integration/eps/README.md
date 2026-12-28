# External EPS checks

The optional integration suite runs outside the normal interpreter tests.
It downloads only the inputs named in [cases.json](cases.json) at fixed
Git commits. Each entry records its upstream size, Git blob ID and expected
viewport in points as x, y, width and height.

| Source | Files | Coverage |
|---|---:|---|
| [Cassandra Collective brand assets](https://github.com/Cassandra-Collective/.github/tree/69d045d62ae767916e6de346d4491c9e9c340db4/brand/eps) | 18 | DOS headers, TIFF previews, color and white marks, fractional bounds |
| [VisiCutR Java parity fixtures](https://github.com/dbambus/VisiCutR/tree/b9a5cfff86bfe5ee3a986417c88d0881e1efcbb9/tests/java_parity) | 10 | Curves, hairlines, origin shifts, dashed strokes, loops, text and transformations |
| [WasmTex test figures](https://github.com/corca-ai/wasmtex/tree/1e9267bf2b724dac810e40ce43fb4e666d1bdbb1/packages/eps-converter/test/fixtures) | 2 | Matplotlib plots with DejaVu Sans as Type 3 and Type 42 |

These are inputs from other projects. The VisiCutR cases exercise a subset
of import behavior and do not test a complete VisiCut installation.
Keep all downloads, embedded fonts and rendered figures in the local build
directory. The MIT license of this repository does not grant rights to the
external assets or marks. See upstream licenses and font notices.

## Reproduce

Use a disposable Linux environment with JDK 25, Maven, Node 24, Ghostscript
and Pillow for the system Python. Install fontconfig, fonts-urw-base35 and fonts-liberation. Treat EPS as executable input. Work from
the repository root.

```sh
mvn -B -ntp install
mvn -B -ntp -Pbrowser -DskipTests package
node browser/build.mjs --copy-only
/usr/bin/python3 integration/eps/fetch.py
export POSTSCRIPT_SANS=/usr/share/fonts/opentype/urw-base35/NimbusSans-Regular.otf
export POSTSCRIPT_CONTROL_SANS="$(fc-match -f '%{file}' 'Liberation Sans:style=Regular')"
node integration/eps/regression.mjs
/usr/bin/python3 benchmarks/eps-interop/check_fonts.py
node examples/eps/test.mjs
mvn -B -ntp -f java-postscript-fop/pom.xml -Deps.cases="$PWD/target/eps-cases" -Dtest=PublicationTest test
```

The VisiCutR text sample requests Helvetica without embedding it. The JVM
uses the configured Java2D fonts. The functional checks on both portable
engines map that name to the local Nimbus Sans Regular OTF file and verify
both glyph regions separately from the line beneath them. A second call
without the font must fail to prevent state leaking between jobs. The
[original measurement](../../benchmarks/eps-interop/RESULTS.md) supplied
no host fonts to either engine and excluded this case from timing ratios.

The regression checks validate the directory and expected DSC bounds.
Each of the 90 PDFs must rasterize to one nonblank transparent page with
the specified dimensions at 144 dpi, within one pixel. This catches empty
output and incorrect cropping. The [matched comparison](../../benchmarks/eps-interop/README.md)
compares alpha and ink against the source outside the timed interval and
includes only qualified pairs in the relative cost.

The **EPS interoperability** workflow is opt-in. Dispatch it manually for
integration tests. Enable its comparison checkbox only when needed. A
same-repository PR titled with `[compare-wasmtex]` also opts in on opening.
The measurement step skips updates and reruns. This workflow does not
publish packages. Its seven-day artifact contains the VSIX and, when run,
the comparison JSON and tables.
