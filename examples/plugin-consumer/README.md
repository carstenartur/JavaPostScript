# Use JavaPostScript plugins from GitHub

JDK 25 is required. This example resolves the two optional JARs from
[the Maven branch](https://github.com/carstenartur/JavaPostScript/tree/maven-repository).
The example uses version `0.1.0-alpha.5` for both plugins.
For a fixed repository snapshot replace maven-repository in the URL with
baa4d8ea0925a53e2c2d7eedf69d2a5c3ae330fc.

For an ImageIO-only application keep just java-postscript-imageio.
For a FOP-only application keep java-postscript-fop and your existing FOP
runtime. Each alpha.5 plugin bundles the interpreter. Keep their versions aligned
when installing both. Only use them with trusted input. ImageIO can execute
PostScript automatically when opening a file. See [security](../../SECURITY.md).

To test the current thin plugins together, run `mvn clean install` and
`bash scripts/build-plugins.sh` from the repository root. This overrides
`jps.version` for the local consumer and checks for duplicate classes.
The commands below use the published alpha.5 versions.

Run from this directory on Linux or macOS with Maven 3.9.11:

```sh
mvn compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath -Dmdep.outputFile=target/deps.txt
java -cp "target/classes:$(cat target/deps.txt)" Consumer
```

Or with Gradle 9.2.1:

```sh
gradle run
```

Both commands check a blue rectangle and a yellow circle with ImageIO
and write example.pdf through FOP. Inspect the PDF using PyMuPDF:

```sh
python3 - <<'PY'
import pymupdf
with pymupdf.open('example.pdf') as pdf:
    assert len(pdf[0].get_drawings()) == 2
    assert not pdf[0].get_image_info()
PY
```

The example resolves third-party dependencies such as Apache FOP from
Maven Central. For a fully offline application with preinstalled FOP,
use the [standalone JARs](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.5).
The [alpha.6 release](https://github.com/carstenartur/JavaPostScript/releases/tag/v0.1.0-alpha.6)
provides newer standalone JARs. The Maven and Gradle builds in this
directory use the versions published on the Maven branch.
