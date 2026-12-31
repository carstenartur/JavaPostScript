# Experimental PostScript compatibility

The JVM interpreter supports a substantial, growing subset of PostScript Level
1–3 syntax, stacks, composite objects, procedures, graphics, font rendering,
streaming image/filter data, page output, resource dictionaries and selected
page-device options. SVG, PNG and PDF adapters share a device-independent page
model. The optional JavaScript/Wasm build uses the same interpreter for SVG, raster navigation and EPS-to-PDF
conversion. Desktop-specific services are unavailable in the portable build.

The [operator inventory](docs/conformance.tsv) tracks registered names, including
constants and delimiters. Registration alone does not establish support for every operand variant,
error behavior, security feature or device configuration. See the [conformance
notes](docs/CONFORMANCE.md) for verified scope and current limitations.

Each execution starts with fresh interpreter state. Numeric values are stored
using doubles with a signed 32-bit integer range. Radix literals are
interpreted as 32-bit patterns. The interpreter reports LanguageLevel 3.
By default, `copypage` retains marks for older jobs. For Level 3 page clearing,
use `vm.withCopyPageMode(Interpreter.CopyPageMode.ERASE_LEVEL_3)`.
Both modes preserve the graphics state. See the [level inventory](docs/CONFORMANCE.md#language-level-inventory).

Composite values can be cyclic;
host code must avoid recursive traversal without cycle detection. Files are
denied unless a host explicitly configures a virtual named-file policy. Operation,
allocation and input limits help bound work but are not an OS sandbox.
