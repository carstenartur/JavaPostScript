"""Verify the runtime actually resolved by the external Maven example."""
import os
from pathlib import Path
from zipfile import ZipFile

import release_metadata as metadata


def verify():
    metadata.check()
    version = metadata.POM.findtext("{*}version")
    core = {p.name for p in metadata.core_jars()}
    consumer = metadata.ROOT / "examples/plugin-consumer/target/deps.txt"
    runtime = [Path(p) for p in consumer.read_text().strip().split(os.pathsep)]
    expected = core | {f"{artifact}-{version}.jar" for artifact in ("java-postscript", *metadata.PLUGINS)}
    resolved = [p.name for p in runtime if p.name.startswith(("document-", "java-postscript-"))]
    if sorted(expected) != sorted(resolved):
        raise SystemExit(f"Unexpected consumer dependencies: {resolved}")

    notice = (metadata.ROOT / "LICENSE").read_bytes()
    commands = (metadata.ROOT / "NOTICE").read_bytes()
    owners = {}
    for jar in runtime:
        with ZipFile(jar) as archive:
            if jar.name in expected and archive.read("META-INF/LICENSE") != notice:
                raise SystemExit(f"Review MIT notice before building desktop assemblies: {jar}")
            if jar.name in expected - core and archive.read("META-INF/NOTICE") != commands:
                raise SystemExit(f"Incorrect command list notice in {jar}")
            for entry in archive.namelist():
                if not entry.startswith("io/github/carstenartur/") or not entry.endswith(".class"):
                    continue
                if entry in owners:
                    raise SystemExit(f"{entry} occurs in both {jar} and {owners[entry]}")
                if entry.startswith("io/github/carstenartur/document/") and jar.name not in core:
                    raise SystemExit(f"{entry} embedded in {jar}")
                owners[entry] = jar

    services = {
        "java-postscript-fop": "org.apache.xmlgraphics.image.loader.spi.ImageConverter",
        "java-postscript-imageio": "javax.imageio.spi.ImageReaderSpi",
    }
    for module, service in services.items():
        path = metadata.ROOT / module / "target" / f"{module}-{version}-standalone.jar"
        with ZipFile(path) as archive:
            if archive.read("META-INF/LICENSE") != notice:
                raise SystemExit(f"Incorrect license in {path}")
            if archive.read("META-INF/NOTICE") != commands:
                raise SystemExit(f"Incorrect command list notice in {path}")
            for entry in ("META-INF/services/" + service,
                          "META-INF/services/io.github.carstenartur.document.spi.DocumentInput",
                          "io/github/carstenartur/document/Page.class",
                          "io/github/carstenartur/postscript/Interpreter.class"):
                if not archive.read(entry):
                    raise SystemExit(f"Empty {entry} in {path}")


if __name__ == "__main__":
    verify()
