# Browser and npm portability

The Maven browser profile compiles the Java interpreter and portable
renderers to JavaScript modules and WebAssembly GC with TeaVM 0.17.1.
The [npm package](../browser/README.md) provides typed APIs for SVG,
raster navigation and EPS-to-PDF conversion, plus a worker entry point.
The [raw TeaVM exports](document-core.md) also expose low-level rendering
and shared document operations.

Portable services cover unhinted TrueType glyf and OpenType CFF1/CFF2
outlines, TTC faces, sequential and progressive Huffman JPEG, polygon
clip intersections and stroke outlines. Curves and round joins use
approximations. Desktop fonts and system ICC profiles are unavailable
unless the host supplies suitable font data or color tables.

The [browser package workflow](../.github/workflows/browser-package.yml)
tests the generated engines in Node and Chromium. The
[release workflow](PUBLICATION.md#release-automation) handles publication.

Untrusted documents still require host-level budgets and worker termination.
