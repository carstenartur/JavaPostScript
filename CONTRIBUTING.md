# Contributing

Start with the [developer guide](DEVELOPMENT.md). Keep a pull request focused
on one behavior and include a minimal regression test. Explain expected stack
effects, the reference section or a reproducible black-box comparison, and
any remaining differences. Include JS and Wasm results for portable changes.

Submit material you can license under MIT. Document original authorship or
the upstream URL, version, license and modifications for each imported asset.
Follow [the provenance policy](CLEANROOM.md). Avoid customer documents,
proprietary fonts, generated third-party prologues and copied interpreter code.
Report sensitive findings through [the security process](SECURITY.md).

## Provenance in pull requests

- Name the specification, edition and section for changes to language or
  format behavior. Explain how you derived the expected test result.
- Identify the origin and license of fixtures. Include generation steps for
  synthetic data. Report any relevant exposure to other interpreter internals
  before submitting code. Use Ghostscript only for black-box comparisons.
- Describe substantial [AI assistance](AI-DEVELOPMENT.md), including the
  tools, affected components, independent checks and outstanding uncertainty.
  Review generated code and confirm you can contribute it under MIT.
- List the tests you ran and any differences you observed. If the origin of
  a contribution is uncertain, flag it for review before merging.
