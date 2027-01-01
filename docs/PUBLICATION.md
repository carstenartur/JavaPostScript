# JavaPostScript distribution and verification

## Published artifacts

| Channel | Version | Contents |
| --- | --- | --- |
| [GitHub prerelease](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.6) | 0.1.0-alpha.6 | Unsigned distribution ZIP, standalone FOP and ImageIO plugin downloads and SHA256SUMS |
| [npm](https://www.npmjs.com/package/@carstenhammer/java-postscript) | 0.1.0-alpha.6 | JavaScript, Wasm GC, TypeScript declarations and worker entry point. Both `latest` and `alpha` select this version. |
| [GitHub Maven repository](https://github.com/carstenartur/JavaPostScript/tree/maven-repository) | 0.1.0-alpha.5 | FOP and ImageIO artifacts for the [Maven and Gradle example](../examples/plugin-consumer/README.md) |
| [Browser playground](https://carstenartur.github.io/JavaPostScript/) | npm 0.1.0-alpha.6 for normal rendering | Debugging, drawing inspection and profiling use the [deployed source build](../demo/README.md). |

The GitHub and npm releases are independent of Maven Central. Alpha.6 is
available for [local Maven installation](USER_GUIDE.md#local-maven-installation)
from the ZIP. The [VS Code extension](../vscode/README.md) is built separately.
The ImageIO JAR also provides the [Fiji importer](../java-postscript-imageio/README.md#imagej-1x-and-fiji).

## Verify a download

The [release ZIP](https://github.com/carstenartur/JavaPostScript/releases/download/v0.1.0-alpha.6/JavaPostScript-0.1.0-alpha.6.zip)
has SHA-256 `6a7cf75e07d1e96f81c8d0dfbc370450559cf194b1ca7a26f2019ffffde06dff`.
The manifest **inside** the ZIP covers the eleven payload files. The ZIP
and the manifest itself are outside that list.

```sh
unzip JavaPostScript-0.1.0-alpha.6.zip -d alpha6
(cd alpha6 && sha256sum -c SHA256SUMS)
```

For a single plugin, use its entry from the separately downloadable
[SHA256SUMS](https://github.com/carstenartur/JavaPostScript/releases/download/v0.1.0-alpha.6/SHA256SUMS).
The plugin JARs contain the interpreter and require Java 25. Automatic
discovery can enable PostScript execution in an existing application.
See [security considerations](../SECURITY.md).

## Software bills of materials

Current source builds stage a thin interpreter, its POM, sources and
Javadoc, seven shared JARs, thin and standalone versions of both plugins
and the npm tarball. The six CycloneDX 1.6 inventories each identify a
runtime artifact by SHA-256.

- The Java inventory records the MIT [Document Core modules](../DEVELOPMENT.md).
  The ZIP includes their exact Maven binaries.
- The [FOP](../java-postscript-fop/README.md) and
  [ImageIO](../java-postscript-imageio/README.md) inventories describe the
  respective plugin artifacts. Host applications are separate installations.
- The npm inventory includes the generated TeaVM runtime and conservative
  class library inputs. The compiler can remove some or all of JZlib and
  Joda-Time. The [browser notices](../browser/THIRD_PARTY_NOTICES.md) cover
  packaged third-party material.

The [MIT license](../LICENSE) covers the project's original code. Keep the
[command list and trademark notice](../NOTICE) with it. Core and plugin
JARs carry both files under `META-INF`. The npm package retains the same
notice in `THIRD_PARTY_NOTICES.md`. See the [rights review](../CLEANROOM.md#rights-and-attribution).
External EPS
fixtures, system fonts, profiles, Ghostscript, FontTools and veraPDF
are separate inputs or tools. The [provenance notes](../CLEANROOM.md)
describe the implementation and the role of reference renderers.

## Release automation

The [release workflow](../.github/workflows/deploy-release.yml) runs on
`main`. It takes the version without the leading `v`. The default `verify`
mode stages the distribution locally on the runner. `github` creates the
prerelease, `npm` publishes the browser package and `both` publishes to
npm after GitHub succeeds.
Publication requires successful CI and quality checks for the selected
commit. The preparation job builds and tests the distribution, verifies
the manifest and performs an npm dry run. The publishing jobs verify the
manifest digest and the payload before using the staged files.

GitHub creates a prerelease for the selected commit. npm uses trusted
publishing with the GitHub environment `release`. Publishing with the
`alpha` tag and managing `latest` require separate permissions in the
[trusted publisher configuration](https://www.npmjs.com/package/@carstenhammer/java-postscript/access).
The trusted publisher is `carstenartur/JavaPostScript`, workflow
`deploy-release.yml`. The npm permissions are **Allow npm publish** and
**Allow npm dist-tag**. The workflow waits for registry availability and
checks the registry integrity against the tarball. Promotion checks both
tags and installs the package without a version in an empty directory.

The [alpha.6 promotion log](https://github.com/carstenartur/JavaPostScript/actions/runs/52288483109)
records the default installation and API import. The
[playground workflow](../.github/workflows/pages.yml) handles site deployment
and the [desktop and mobile browser checks](https://github.com/carstenartur/JavaPostScript/actions/runs/52287538211)
separately.

## Maven Central

The [Central workflow](../.github/workflows/central.yml) targets
**0.1.0-alpha.5**. It pins the GitHub ZIP by SHA-256 and the Maven repository
by commit. The binary JARs come from the release. Plugin POMs, sources and
Javadoc come from the pinned repository. The target version describes the
workflow inputs and does not establish publication on Central.

| Mode | Behavior |
| --- | --- |
| `verify` | Verifies coordinates, checksums and twelve detached signatures using a disposable key. Discards the bundle. |
| `preflight` | Checks release signing and token presence on main without testing Portal access or uploading. |
| `stage` | Uses the release key and sends a user-managed deployment to the Central Portal for manual approval. |

The signing jobs use `MAVEN_GPG_KEY`, `MAVEN_GPG_PASSPHRASE` and an
optional `MAVEN_GPG_FINGERPRINT`. The two Central token fields are
`CENTRAL_USERNAME` and `CENTRAL_PASSWORD`. The [repository generator](../scripts/plugin_repository.py)
produces a single-version Maven layout from matching release inputs.

## Local verification

The [preparation script](../scripts/prepare-alpha.sh) creates an unsigned
distribution in `target/distribution` without publishing it. It runs from a
clean checkout with JDK 25, Maven, Python 3.12+, Node 24, npm and `jq`.
`CHROMIUM_EXECUTABLE` selects an existing Chromium installation.

```sh
bash scripts/prepare-alpha.sh 0.1.0-alpha.6
```

The script installs the core locally, builds both plugins, runs the
Java and npm tests, packs the browser runtime and checks the staged
distribution with consumer and Chromium tests. Existing output directories
are protected against accidental replacement.

### Two-build verification

The [extended rehearsal](../scripts/rehearse-release.py) exports the Git
index twice and compares the outputs from independent builds. It uses
Python 3.12+, FontTools, Pillow, Ghostscript, veraPDF, Chromium and a local
sRGB ICC profile. Untracked files are excluded.

```sh
(cd browser && npm ci)
python3 scripts/rehearse-release.py --srgb "$SRGB_PROFILE"
```

The `--offline` option uses cached build dependencies. The optional
`--corpus` mode uses five local EPS fixtures, `--cmyk` and the
[host font settings](../browser/README.md#supply-a-host-font).
Adding `--rgb` enables calibrated browser comparisons. These inputs are
separate from the [30-file EPS interoperability suite](../integration/eps/README.md).

### Release evidence

The rehearsal writes `target/rehearsal.md` with the source tree, tool
versions, test results and artifact digests. The [distribution verifier](../scripts/verify-distribution.py)
checks the full inventory, rebuilds classes from source, compares the
class files, regenerates the inventories and validates the checksums.
The [consumer smoke test](../scripts/smoke-consumers.py) exercises the Java
and npm packages in a temporary directory.

```sh
python3 scripts/check-release-evidence.py --notes target/rehearsal.md
```

The evidence check covers the Java JAR, npm tarball and both plugins.
With `--timings` it also checks the candidate JAR and fixture digests.
Performance results retain their original revision and measurement scope.

## Citation and archive metadata

The [project DOI](https://doi.org/10.5281/zenodo.25680025) identifies the
project across versions. The [citation guide](../CITATION.md) distinguishes
a release tag from a version-specific Zenodo DOI. The
[metadata checker](../scripts/release_metadata.py) verifies the Maven and
npm identities, citation file, CodeMeta and Zenodo metadata.
