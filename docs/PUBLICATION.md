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

## Pre-publication review on 2026-12-26

The historical sample comprises 262 eps-corpus ZIPs, 110,873,953 bytes in
total. Their SHA-256 values matched the recorded artifact digests. Inspection
of 10,846 entries found 179 archives with both font and procedure declarations.
Examples include Computer Modern fonts, tex.pro and l3backend-dvips.pro.
Do not infer redistribution rights from the project license. Review historical
uploads before making them accessible, or confirm expiry or authorized removal.
The review did not delete artifacts. Current package checks compare actual
JAR and npm payloads with the checkout.

Run `python3 scripts/audit-publication.py --artifacts /path/to/zip-directory`
for a read-only indicator scan. To inspect reachable Git objects from a full
mirror, run `python3 /path/to/scripts/audit-publication.py --history` inside it.
Confirm ref coverage separately. Patterns cover selected credential formats,
home directories and DSC markers. They cannot establish that all secrets or
third-party content have been found. The historical review above covers
artifacts and repository metadata, with full remote object review outstanding.

FontTools and veraPDF are external tools. The project does not ship their
executables or an ICC profile. Check rights for each font instance and output
profile before distributing generated documents. The embedded font permission
flags checked by the helper are only a preliminary screen.

## Follow-up audit after the archive feature

**Visibility decision pending. Keep the existing repository private until
historic diagnostics have been reviewed or have expired.**

- The GitHub tree walk covered 640 distinct snapshots and 923 unique file
  blobs from the recorded history and branch tips. The 336 files at the
  reviewed baseline matched the repository by Git object ID. The other
  587 historical contents matched the lengths reported by GitHub. Selected
  private-key and credential patterns produced no hits. There were no tag
  refs at review time. This is a file-content scan, with no assurance about
  deleted refs, issue attachments, logs, discussion text or author metadata.
- Every one of the 179 affected EPS specimens contained six SIL OFL 1.1 font
  notices and a LaTeX Project Public License notice. Review the
  [OFL embedding guidance](https://openfontlicense.org/ofl-faq/) and
  [LPPL](https://www.latex-project.org/lppl/lppl-1-3c/). Preserve original
  notices and check dvips prologue terms separately. Generated EPS stays
  out of release packages.
- Of 2,247 indexed Actions artifacts, a separate digest-checked sample of
  100 ZIPs included all 65 JFR archives. All 173 recordings contained events
  for initial environment variables and running processes. Review event
  categories without printing their values. These findings do not establish
  that an active credential was exposed. Check retention again before any
  visibility change. The latest recorded JFR expiry was 2027-03-25 UTC.
- Four manual profiling workflows now upload selected text reports for
  seven days. The corpus and quality jobs use test text summaries instead of
  test XML with JVM properties. Existing uploads and historical workflow
  definitions are unchanged. Review old branches before running them.
- GitHub reported main as unprotected at review time. Confirm repository
  rules, vulnerability reporting, outside-contributor permissions and the
  intended release scope with the owner. No visibility change or deletion
  was performed by this audit.

## Local release rehearsal

Use a fresh checkout, JDK 25, Maven, Python, FontTools, Pillow, Ghostscript,
veraPDF and Chromium. Install the pinned browser development dependencies
with npm ci in browser/. Set CHROMIUM_EXECUTABLE for a system installation
and SRGB_PROFILE to a local sRGB ICC file.

### Two-build verification

Run the following command at the repository root with a clean checkout
or fully staged changes. It exports the Git index twice, builds in separate
temporary directories and moves the unsigned bundle to target/distribution
only after successful validation. It refuses to overwrite an existing
bundle. Untracked files are excluded. The build requires Python 3.12+.

```sh
python3 scripts/rehearse-release.py --srgb "$SRGB_PROFILE"
```

Add `--offline` to use cached build dependencies. For the extended corpus
use `--corpus /path/to/eps --cmyk /path/to/reference.icc` and set
POSTSCRIPT_SANS and POSTSCRIPT_SERIF to local font paths as in the
[browser instructions](../browser/README.md#supply-a-host-font).
To include the four calibrated browser comparisons, add
`--rgb /path/to/default_rgb.icc` alongside `--cmyk`. Use the same profiles
as the reference Ghostscript installation. Pillow with LittleCMS generates
the temporary display table outside the package.
Without `--corpus`, the rehearsal runs synthetic Ghostscript tests and
skips the five external EPS documents. The script does not invoke a registry
publish command, sign packages or change repository visibility.

### Individual steps

For debugging, run individual commands from the repository root.

```sh
mvn -B -Pghostscript -Dit.test=IndexedNamesIT,NumericDifferentialIT,ErrorDifferentialIT,DecoderDifferentialIT,PdfDifferentialIT,ExtendedDifferentialIT verify
mvn -B -Pbrowser -DskipTests package
(cd browser && npm run copy && npm test && POSTSCRIPT_GS_REFERENCE=1 npm run test:browser && npm pack)
python3 scripts/verify-instance.py --raster --browser
python3 scripts/verify-cff2.py --browser
python3 scripts/verify-pdfa.py --srgb "$SRGB_PROFILE"
python3 scripts/prepare-distribution.py
python3 scripts/verify-distribution.py --browser --srgb "$SRGB_PROFILE"
mvn -B -Pquality verify
```

The staging script checks the tracked source inventory, JAR metadata and npm
payload. It builds source and API documentation JARs, copies the POM, binary
JAR and npm archive, and records checksums. It refuses to overwrite a previous
bundle. The output is an unsigned snapshot for inspection. Select a release
version, rerun on the intended revision, review the historical items above
and sign the final Maven artifacts before any registry publication.

The verification command needs Python 3.12 or later. It checks all seven
checksums, recompiles the source JAR with JDK 25, compares every
class file byte for byte with the binary and checks the Javadoc ZIP. It runs the Node
suite against the unpacked tarball and the veraPDF suite against the
staged binary JAR in a temporary directory. Use the same JDK build for both steps.
With `--browser`, Chromium loads JavaScript, the worker and Wasm GC from
the unpacked tarball. PostScript fixtures and Playwright come from the
checkout. Ghostscript provides reference pixels.

For a reproducibility check, repeat staging in an independent clean checkout
using the same tool versions and add `--compare-with /path/to/second/target/distribution`
to the verification command. The check rejects shared files, extra members
and differences in any archive, POM, SBOM or checksum. All three JARs use
the fixed ZIP timestamp from project.build.outputTimestamp. This timestamp
is unrelated to the publication date. Sign after comparing unsigned builds. Use only locally built inputs.

For the optional browser EPS corpus run, use the
[host font test instructions](../browser/README.md#supply-a-host-font).
Keep reference EPS documents, system fonts, temporary profiles and recordings
outside the release inventory. The release checker runs the Node tests
from the actual package, without installing npm dependencies in the test
directory.

## Software bills of materials

The staging command creates two CycloneDX 1.6 JSON sidecars. Each root
component carries the SHA-256 of the corresponding JAR or npm tarball.
The verifier regenerates both inventories from local metadata and the
staged archives before reviewing all seven checksums.

- The standard JVM build ships no third-party runtime JARs.
- The npm inventory includes the generated TeaVM runtime and conservative
  class library inputs. JZlib and Joda-Time may be partly or entirely
  removed by the compiler. Consult the packaged notices for embedded
  data and source attributions. Review the class library POM and notices
  when upgrading TeaVM.
- Build plugins, test runners, external reference tools and user-provided
  fonts and profiles are outside these product inventories. GitHub's
  [dependency graph export](https://github.com/carstenartur/JavaPostScript/dependency-graph/sbom)
  provides a separate repository inventory when enabled.

Run `python3 scripts/release_metadata.py` to check the POM, npm identity,
runtime dependency assumptions and [citation metadata](../CITATION.md).
After reviewing identity changes, use `--write` to regenerate the CFF,
CodeMeta and Zenodo records. Keep release identifiers specific to this
repository. Attach the final inventories and checksums to the matching
release after rebuilding and signing the selected version.
