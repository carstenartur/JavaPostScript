# AI-assisted development

Carsten Hammer directs JavaPostScript development and sets the scope of
releases. OpenAI ChatGPT and Codex have been used extensively to design
features, write and revise Java and browser code, create tests, investigate
performance, prepare documentation and run authorized release workflows.

For example, the [playground debugger](https://github.com/carstenartur/JavaPostScript/pull/227)
and the [CID reader revision](docs/CID-PROVENANCE.md) involved AI-generated
code and tests. An author name in Git history identifies the committing
account. It does not establish who typed each line or whether a human
reviewed it individually.

## How to evaluate a change

- Follow the cited specification and reproduce the smallest example. An
  implementation and a test generated together can share a mistake.
- Inspect the assertions, expected output and tolerances. Compare with
  external behavior where appropriate. [Conformance](docs/CONFORMANCE.md)
  lists known gaps, and [benchmarks](BENCHMARKS.md) describe measurement scope.
- Check the actual workflow results for the commit being used. Passing CI
  covers the cases exercised. It cannot establish authorship, licensing
  history or complete PostScript compatibility.

## Contributor responsibilities

The contributor is responsible for submitted changes, including generated
material. Explain substantial AI involvement, identify the sources used to
derive behavior and report which checks actually ran. Keep confidential
inputs, credentials and third-party interpreter code out of prompts and
test fixtures. Follow [the provenance policy](CLEANROOM.md) and
[contribution guide](CONTRIBUTING.md).
