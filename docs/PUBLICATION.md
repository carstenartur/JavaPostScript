# Public source and release checklist

## Source repository

GitHub recognizes the root [MIT license](../LICENSE). The same text is
included in the Maven JAR and copied into the browser package. Source access,
a binary release and publication to a package registry are separate decisions.

| Material | Scope and evidence | Before distributing |
| --- | --- | --- |
| Java implementation, docs and examples | Original project material under MIT. See [provenance](../CLEANROOM.md). | Preserve the copyright and permission notice. Confirm contributor rights across history. |
| Synthetic images and fonts | [Font fixtures](../src/test/resources/portable-font/README.md) and [JPEG fixtures](../src/test/resources/portable-jpeg/README.md) document generation. The vertical fixture adds vhea/vmtx to the original triangle. | Keep generator information with the fixtures. Do not substitute customer files. |
| JAR | Default build has no third-party runtime dependency. JUnit, quality plugins and benchmark tooling are separate. | Verify META-INF/LICENSE. Exclude benchmark and test outputs. |
| Browser | TeaVM-generated code and runtime, JZlib, and potential Joda-Time code. See [notices](../browser/THIRD_PARTY_NOTICES.md). | Inspect the actual tarball and review attribution again on dependency changes. |
| Ghostscript | External comparison tool. The two optional native benchmark harnesses link to libgs when built. | Keep Ghostscript, headers and linked binaries out of release packages. Review [upstream licensing](https://ghostscript.com/releases/gsdnld.html) before distributing a linked harness. |
| EPS generators and profiles | Generated EPS can embed third-party prologues and fonts. ICC profiles are supplied by the host. | Review each asset before redistribution. No generated corpus, host profile or font bundle belongs in the default release. |

## Before changing visibility

- [ ] Review all branches, tags, commits, author metadata, issues, pull requests,
  attachments, Actions logs, caches and downloadable artifacts for secrets,
  personal material and third-party rights. The working tree alone cannot establish this.
- [ ] Review historical **eps-corpus** uploads. Earlier workflows archived the
  entire generated directory. Restricting future uploads leaves old artifacts
  intact. Review access and retention before changing visibility.
- [ ] Check organization policy, enable private vulnerability reporting and
  verify the link in SECURITY.md. Restrict default Actions token permissions
  to read, require approval for first-time outside contributors and review
  self-hosted runner exposure. Configure main branch protection for the checks
  that run on every relevant change. Path-filtered jobs need special care.
- [ ] Review the [GitHub visibility consequences](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/setting-repository-visibility).
  Obtain owner sign-off before changing visibility.

Suggested About text: Java 25 interpreter for rendering EPS and PostScript to
PNG, SVG and PDF, with JavaScript and WebAssembly GC browser builds.
Suggested topics: java, postscript, eps, interpreter, pdf, svg, teavm, webassembly.
Issues are useful for reproductions. Keep the repository docs as the primary guide.

## Before releasing binaries

Run the [developer checks](../DEVELOPMENT.md) and [browser build](../browser/README.md)
from a clean checkout. Build the npm archive with npm pack in browser/.
Run `python3 scripts/check-distribution.py` from the root. This checks package
contents against the checkout, including notices. It cannot determine copyright
ownership or cover every transitive license obligation. Record exact versions,
checksums, test evidence and known incompatibilities in release notes.
