# Shared library build and PDF export

This development branch uses the MIT document-core snapshot from the
[AFP development branch](https://github.com/carstenartur/afp/tree/dev/streaming-baseline/document-core).
Use JDK 25 with sibling checkouts. Install the dependency before building
JavaPostScript in a clean environment, including CI. The snapshot is unpublished.

```sh
mvn -f ../afp/document-core/pom.xml install
mvn verify
mvn -Pbrowser -DskipTests package
python scripts/check-vector-pdf.py target/browser/postscript.js "$ICC" verapdf
python scripts/check-vector-pdf.py target/browser/postscript.wasm "$ICC" verapdf
```

The Python checks need Playwright, Chromium and a trusted sRGB display profile.
Set CHROME_BIN for a local Chromium executable. Both tests load local assets,
render two pages and run the external PDF/A-2b validator.

The JVM PdfRenderer still handles device inks, shading functions, rasters
and print settings. PdfObjects writes the common PDF structure and PDF/A-2b
metadata. PostScriptPage adapts basic vector drawings to the neutral Page
contract. The raw TeaVM ES module and Wasm exports provide
`renderVectorPdf(source, budget, width, height, profile, id)`. Width and height
are points at origin (0,0). Pass two nulls for ordinary PDF. For PDF/A use a
trusted sRGB ICC profile and fresh 16-byte identifier, each as a binary string.
The return value is a binary string. Convert it with
`Uint8Array.from(result, c => c.charCodeAt(0))`. The output limit is 32 MiB.
This entry point retains interpreted pages and rejects images, shadings,
stencil clips, duplex and unsupported inks. Run it in a worker for untrusted
jobs and validate archival results. The npm convenience wrapper still exposes SVG.

PortableTrueType and CffOutline use the shared font primitives. The host decoder
delegates JPEG and CCITT to the desktop package. The portable provider handles
bounded Group 4 strips and JPEG. The JVM polygon path keeps PostScript clip and
stroke eligibility in this repository and delegates scan conversion to the library.
