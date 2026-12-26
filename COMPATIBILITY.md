# Experimental PostScript compatibility

The JVM interpreter supports a substantial, growing subset of PostScript Level
1–3 syntax, stacks, composite objects, procedures, graphics, font rendering,
streaming image/filter data, page output, resource dictionaries and selected
page-device options. SVG, PNG and PDF adapters share a device-independent page
model. The optional JavaScript/Wasm build uses the same interpreter and SVG
adapter, with desktop-specific services explicitly unavailable.

The [operator inventory](docs/conformance.tsv) tracks registered names, including
constants and delimiters. All names in that initial inventory are registered,
but registration is not equivalent to implementation of every operand variant,
error behavior, security feature or device configuration. See the [conformance
notes](docs/CONFORMANCE.md) for verified scope and current limitations.

Each execution starts with fresh interpreter state. Numeric values are stored
as doubles with restricted integer operations. Composite values can be cyclic;
host code must avoid recursive traversal without cycle detection. Files are
denied unless a host explicitly configures a virtual named-file policy. Operation,
allocation and input limits help bound work but are not an OS sandbox.
