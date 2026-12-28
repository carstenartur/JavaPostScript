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
- [ ] Check retained artifacts, including generated EPS, JVM recordings and
  diagnostic XML. Do not expose private diagnostics through a visibility change.
- [ ] Check organization policy, enable private vulnerability reporting and
  verify the link in SECURITY.md. Restrict default Actions token permissions
  to read, require approval for first-time outside contributors and review
  self-hosted runner exposure. Configure main branch protection for the checks
  that run on every relevant change. Path-filtered jobs need special care.
- [ ] Review the [GitHub visibility consequences](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/setting-repository-visibility).
  Obtain owner sign-off before changing visibility.

## Maven Central readiness

The [Central workflow](../.github/workflows/central.yml) prepares the core,
FOP and ImageIO modules together. It pins the release ZIP by SHA-256 and
the GitHub Maven repository by commit. The three binary JARs must match
the release. Plugin POMs, sources and Javadoc come from the pinned commit.
Review both pins when updating the version. Confirm the release passed CI
and the coordinates are unused.

The initial plugin repository was generated from the v0.1.0-alpha.5
source tree with JDK 25. Verify the release checksums before using the
following commands with an extracted ZIP and an empty output location:

```sh
mvn install:install-file -Dfile="$RELEASE_DIR/java-postscript-0.1.0-alpha.6.jar" -DpomFile="$RELEASE_DIR/java-postscript-0.1.0-alpha.6.pom"
for plugin in fop imageio; do
  mvn -f "java-postscript-$plugin/pom.xml" org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath -Dmdep.outputFile=target/deps.txt
done
python3 scripts/plugin_repository.py "$RELEASE_DIR" target/plugin-repository
```

The script generates a single-version snapshot. Preserve the published
branch when switching consumers to Central. See the [Maven and Gradle
example](../examples/plugin-consumer/README.md).

1. Run **Maven Central → verify**. This mode requires no credentials.
   It verifies the ZIP, internal checksums, coordinates and POM fields,
   signs with a disposable GPG key and verifies all twelve detached signatures.
   The bundle is discarded. Changes to this workflow or its script also
   trigger this rehearsal on pull requests.
2. Before staging in January 2027, confirm publishing allowance and the
   namespace `io.github.carstenartur` in Central Portal. Publish the public
   signing key and check [Central requirements](https://central.sonatype.org/publish/requirements/).
   As in Photographer, set Actions secrets `CENTRAL_USERNAME` and `CENTRAL_PASSWORD` to
   the two parts of a Central **user token**. Store the ASCII-armored private
   signing key and its passphrase as `MAVEN_GPG_KEY` and
   `MAVEN_GPG_PASSPHRASE`. With multiple primary keys, set the optional secret
   `MAVEN_GPG_FINGERPRINT` to the full fingerprint without spaces.
   A single imported primary key is selected automatically. Use repository
   secrets or scope them to the protected GitHub environment `release`.
   Run **preflight** on `main` to verify signing with the release key.
   This checks token presence only and discards the bundle without uploading.
   It does not test Portal access, allowance or public key availability.
3. Dispatch **stage** on `main` only. It repeats verification, signs in
   an isolated GPG directory and uploads via the
   [Portal API](https://central.sonatype.org/publish/publish-portal-api/)
   in `USER_MANAGED` mode. Review the deployment ID in Central Portal.
   On a timeout, check the existing deployment before retrying.
4. Approve publication manually after validation. Test a new Maven consumer
   with an empty local repository before updating the README. GitHub and
   npm releases remain independent of Central.

## Standalone and joint artifacts

Stage only a clean standalone build with the bundled document-core tree.
The publication tools check both Java source roots, rebuild every class
and include the MIT core in both runtime inventories. The optional
`-Ddocument.core.jar` mode is for the shared development reactor.
Publishing a standalone binary does not publish an independent core artifact.

## Before releasing binaries

Run the [developer checks](../DEVELOPMENT.md) and [browser build](../browser/README.md)
from a clean checkout. Build the npm archive with npm pack in browser/.
Run `python3 scripts/check-distribution.py` from the root. This checks package
contents against the checkout, including notices. It cannot determine copyright
ownership or cover every transitive license obligation. Record exact versions,
checksums, test evidence and known incompatibilities in release notes.

Confirm permissions before distributing font instances or output profiles.
The embedding flags checked by the font helper are a preliminary screen.
The packages exclude host profiles, FontTools and veraPDF.

## Visibility and retained artifacts

Publish reviewed release packages only. Generate the EPS corpus locally from
the [sources](../corpus/README.md). Never upload generated EPS, raw profiles
or full build directories. Review existing artifacts separately from Git history.

## Publish an alpha from GitHub Actions

Use [JavaPostScript release](../.github/workflows/deploy-release.yml) on
`main`. Set the same new alpha version in the POM, npm package, lockfile
and [release notes](RELEASE-NOTES.md). Complete the local rehearsal below
before publishing. Choose the exact version without a leading `v`.

| Destination | Result |
| --- | --- |
| `verify` (default) | Build, test and stage the unsigned bundle. Run npm in dry-run mode. |
| `github` | Create the GitHub prerelease and attach the ZIP, both standalone plugin JARs and SHA256SUMS. Existing tags stop the job. |
| `npm` | Publish with `alpha`, set `latest` to the same version and verify both tags. |
| `both` | Create the GitHub prerelease first. Publish to npm only if that succeeds. |

Publication requires successful CI and Code quality push runs on the same
commit. The jobs consume the same checksummed artifact. If npm fails after
GitHub succeeds, check the registry first. For an unpublished version,
prefer rerunning only the failed job while the original artifact is available.
Never bump a version just to test the workflow.

Configure a GitHub Actions trusted publisher in the
[npm package settings](https://www.npmjs.com/package/@carstenhammer/java-postscript/access)
with owner `carstenartur`, repository `JavaPostScript`, workflow filename
`deploy-release.yml`, environment `release`. Enable both **Allow npm publish** and **Allow npm dist-tag**.
The second permission lets the workflow update the default install version.
If promotion fails after publishing, check `npm view @carstenhammer/java-postscript dist-tags`.
Confirm that `alpha` still points to this release and that no newer release
exists before running `npm dist-tag add @carstenhammer/java-postscript@VERSION latest`
with the exact version. Verify both tags again. Do not republish the tarball.
Restrict that GitHub environment to `main` where supported. Only the npm
job can request an OIDC token. No stored npm token is needed.
[Provenance](https://docs.npmjs.com/trusted-publishers/) is enabled when
the source repository is public. Publishing the npm package makes the
browser code public even if the repository is private.

For a local check, run `bash scripts/prepare-alpha.sh 0.1.0-alpha.6` with
the version of your checkout, JDK 25, Maven, Node 24, Python 3.12 and jq.
Use a fresh checkout. Set `CHROMIUM_EXECUTABLE` to an installed Chromium
to avoid Playwright's browser and system dependency installation.
The workflow does not sign Maven artifacts or deploy to Maven Central.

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
bundle. For 0.1.0-alpha.2, compare the source tree ID in the rehearsal
report with the intended Git tree. Rebuild if it changes. Check the
registry coordinates and sign the verified Maven artifacts with the
maintainer key before publication. Review repository history separately
before changing repository visibility.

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

## Consumer installation check

Run `python3 scripts/smoke-consumers.py` against the verified distribution
with JDK 25 and Node 22 or newer. The check runs a Java source client with
only the binary JAR on the class path. A separate client installs the npm
archive offline in a temporary directory with an empty cache and lifecycle
scripts disabled. It imports the package by its public name, reads the
worker and Wasm exports and compares Java, JS and Wasm SVG output for a
vector fixture. Chromium tests separately exercise actual worker execution.
This check uses local archives and does not query a registry.

## Release evidence

A successful rehearsal refreshes `target/rehearsal.md` with the Git tree,
tool versions, test and skip counts, coverage, duplication groups, optional
checks and verified runtime digests. The rehearsal installs the staged npm
archive offline in a fresh directory, checks the worker and Wasm exports and
compares SVG output from Java, JavaScript and Wasm. Coverage comes from
the quality build before the separate integration runs. It leaves edited
release notes untouched. Copy the draft into a new report or update an existing
one after checking the versions and coverage.

After recording runtime digests in `target/release-evidence.md` as described in the [release notes](RELEASE-NOTES.md),
run `python3 scripts/check-release-evidence.py`. Add
`--timings /path/to/paired.json` when reporting local measurements.
The check compares each staged binary with its documented SHA-256 and
CycloneDX component. It also checks the candidate JAR identity in the
optional report. The full distribution verification remains necessary
for the other files, package contents and tests.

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

Keep the reference input digest table from the rehearsal. Use the same
five EPS files for the comparison and the strict corpus check. With
`--timings`, the evidence verifier requires a matching JAR and all five
fixture digests. The profile hashes identify the local inputs without
including profile files or local paths in the report.

## Verify the Zenodo archive

After publishing a GitHub release, check the Zenodo record for the exact tag
and author. Verify that its version DOI links back to the
[project DOI](https://doi.org/10.5281/zenodo.25680025) via `IsVersionOf`.
Add the verified version DOI to the matching release notes and update the
[version citation example](../CITATION.md).

Keep the project DOI in `scripts/release_metadata.py` for `CITATION.cff`
and `codemeta.json`. The README badge uses the same DOI across releases.
Leave the DOI field out of `.zenodo.json` so Zenodo can assign a new DOI
to each archived release.
