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

Each new job starts with fresh interpreter state. A debugger session
can resume a paused job. [Playground level checks](demo/README.md#inspect-operators-and-language-levels)
distinguish non-executing source hints from separate executions in the three
explicit profiles. A successful path can leave other branches untested.
The debugger uses the same visibility and resource rules as the selected profile.
Numeric values are stored
using doubles with a signed 32-bit integer range. Radix literals are
interpreted as 32-bit patterns. The default compatibility profile reports
`languagelevel` 3 and retains marks after `copypage` for older jobs.
Explicit Levels 2 and 3 report 2 and 3 respectively. Level 1 has no
`languagelevel` binding. All three profiles preserve graphics parameters
after `copypage`. See the [level inventory](docs/CONFORMANCE.md#language-level-inventory).

Composite values can be cyclic;
host code must avoid recursive traversal without cycle detection. Files are
denied unless a host explicitly configures a virtual named-file policy. Operation,
allocation and input limits help bound work but are not an OS sandbox.

## Choose a workload

| Workload | What to check |
| --- | --- |
| Preview, archive inspection and PS/EPS import | Compare representative pages, including fonts, image filters and bounding boxes. The [600 dpi study](benchmarks/ps600/README.md) covers first pages on a configured JVM. |
| Level-specific programs | Select the intended profile and test the required operands and error paths. [Level 1 and 2 bindings](conformance/level12.md) have a separate reference check. |
| Level 3 font sets | CFF1 is built in. [Type 14](conformance/chameleon.md) needs a compatible host reader. Synthetic tests establish the interface only. |
| Press output and printer control | Verify separations, overprint, screens, trapping and media handling on the target device. The virtual device lacks physical hardware and full in-RIP trapping. |
| Untrusted input | Isolate execution and configure budgets, external files and resources. Follow the [security guide](SECURITY.md). |

The [five open matrix rows](conformance/remaining.md) include a human
review for each level. The project claims no Adobe certification.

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

### Inspect built-in resources before running a job

```java
var vm = new Interpreter(100_000, new PortableTrueType(), 1_000_000,
        100_000, 100_000, new PortableJpegDecoder())
        .withLanguageLevel(LanguageLevel.LEVEL_3);
var resources = vm.capabilities();
boolean jpeg = resources.filters().contains("DCTDecode");
boolean fax = resources.filters().contains("CCITTFaxDecode");
boolean type14 = resources.fontTypes().contains(14);
```

Here `jpeg` and `fax` are true and `type14` is false. The default constructor
does not install these image decoders. The immutable inventories describe
the host configuration and selected profile. They contain no job-defined
resources or list of actual installed font faces. Level 1 has no named
resource interface, so all three inventories are empty. Use
`resources.halftoneTypes()` to inspect the available screen dictionaries.

Profiles are experimental. The [version 1.0 criteria](conformance/README.md)
also require testing individual operand variants, device behavior, fonts,
filters and error paths. A profile never grants additional host permissions.
