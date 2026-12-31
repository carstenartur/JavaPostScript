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

## Select a language profile

```java
var base = new Interpreter(100_000);
var level1 = base.withLanguageLevel(LanguageLevel.LEVEL_1);
var level2 = base.withLanguageLevel(LanguageLevel.LEVEL_2);
var level3 = base.withLanguageLevel(LanguageLevel.LEVEL_3);
```

The constructors continue to use `LanguageLevel.COMPATIBILITY`. An explicit
profile selects the base operators and standard dictionary entries. Compiled
programs retain their profile. Use the same profile when executing them.
The JavaScript and Wasm GC SVG entry points accept `languageLevel: 1`, `2`
or `3`. Other browser entry points still use the compatibility profile.

Level 1 has a two-dictionary base stack and no languagelevel entry. It uses
fixed user dictionary capacity, copies dictionary access and scans strings
with shared parenthesized intervals. Level 2 enables immediate names, ASCII85
literals, binary tokens and dictionary delimiters. Later resource families
and their operators are hidden in earlier profiles. Jobs can still define
their own names. Level 3 selects page clearing after copypage. An explicit
`withCopyPageMode` call after profile selection overrides only that policy.

Profiles are experimental. The [version 1.0 criteria](conformance/README.md)
also require testing individual operand variants, device behavior, fonts,
filters and error paths. A profile never grants additional host permissions.
