# Browser and npm portability

The optional Maven browser profile compiles the same interpreter and SVG
renderer to JavaScript modules and WebAssembly GC with TeaVM 0.17.1. Java 25
builds, Node cross-backend tests and real Chromium canvas tests are supported.
The npm package contains generated code, TypeScript declarations, and a
worker entry point, not a hand-maintained second interpreter.

The portable service implementations are bounded and independent of
java.desktop: embedded TrueType glyf and OpenType CFF1 outlines (unhinted), TTC faces, sequential/progressive
Huffman JPEG, polygon clip intersections (including holes), and nominal device-width and non-hairline
stroke outlines. Curves and round joins/caps are approximated; desktop standard
fonts and ICC are not implicitly available.

The opt-in packaging workflow includes the browser test. No registry release
or performance benchmark is triggered automatically. See browser/README.md
for local commands.

Untrusted documents still require host-level budgets and worker termination.
