"""Stage an unsigned local review bundle from a fresh build. Never publish or sign."""
from pathlib import Path
from datetime import datetime
import hashlib
import json
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile
import release_metadata

release_metadata.check()

root = Path(__file__).resolve().parents[1]
target = root / "target"
version = ET.parse(root / "pom.xml").findtext("{*}version")
stem = f"java-postscript-{version}"
package = json.loads((root / "browser/package.json").read_text())
npm = package["name"].lstrip("@").replace("/", "-") + "-" + package["version"] + ".tgz"
destination = target / "distribution"
if destination.exists():
    raise SystemExit("Use a fresh build directory to avoid mixing review bundles")


epoch = ET.parse(root / "pom.xml").findtext("{*}properties/{*}project.build.outputTimestamp")
timestamp = datetime.fromisoformat(epoch).timetuple()[:6]


def add_entry(jar, path, name):
    info = zipfile.ZipInfo(name, timestamp)
    info.create_system = 3
    info.external_attr = 0o100644 << 16
    jar.writestr(info, path.read_bytes(), compress_type=zipfile.ZIP_DEFLATED)


def run(*command):
    subprocess.run(command, cwd=root, check=True)


run(sys.executable, "scripts/audit-publication.py")
run(sys.executable, "scripts/check-distribution.py")
with tempfile.TemporaryDirectory(dir=target) as folder:
    tmp = Path(folder)
    stage = tmp / "review"
    stage.mkdir()
    api = tmp / "api"
    sources = tmp / "sources"
    for folder in ("src/main/java",):
        tracked = subprocess.check_output(["git", "ls-files", "-z", "--", folder], cwd=root)
        paths = {root / name for name in tracked.decode().split("\0") if name.endswith(".java")}
        if not paths or paths != set((root / folder).rglob("*.java")):
            raise SystemExit("Unexpected source inventory in " + folder)
        for path in paths:
            output = sources / path.relative_to(root / folder)
            if output.exists():
                raise SystemExit("Duplicate source " + output.name)
            output.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, output)
    # VectorRgb is package-private. Keep the public API check independent of
    # incubator warnings while shipping and verifying all Java sources.
    internal = sources / "io/github/carstenartur/postscript/render/VectorRgb.java"
    run("javadoc", "-quiet", "-Werror", "-Xdoclint:all,-missing", "-notimestamp", "-d", api,
        "-classpath", release_metadata.core_classpath(),
        *(p for p in sorted(sources.rglob("*.java")) if p != internal))
    files = sorted(sources.rglob("*.java"))
    if not (api / "index.html").is_file():
        raise SystemExit("Missing Javadoc output")
    for classifier, base, entries in [("sources", sources, files), ("javadoc", api, api.rglob("*"))]:
        with zipfile.ZipFile(stage / f"{stem}-{classifier}.jar", "w", zipfile.ZIP_DEFLATED) as jar:
            for name in ("LICENSE", "NOTICE"):
                add_entry(jar, root / name, "META-INF/" + name)
            for path in sorted(entries):
                if path.is_file():
                    add_entry(jar, path, path.relative_to(base).as_posix())
    shutil.copyfile(root / "pom.xml", stage / f"{stem}.pom")
    shutil.copyfile(target / f"{stem}.jar", stage / f"{stem}.jar")
    shutil.copyfile(root / "browser" / npm, stage / npm)
    for jar in release_metadata.core_jars():
        shutil.copyfile(jar, stage / jar.name)
    plugins = []
    for module in release_metadata.PLUGINS:
        for suffix in ("", "-standalone"):
            output = stage / f"{module}-{version}{suffix}.jar"
            shutil.copyfile(root / module / "target" / output.name, output)
            plugins.append(output)
    for artifact in [stage / f"{stem}.jar", stage / npm, *plugins]:
        artifact.with_suffix(".cdx.json").write_text(release_metadata.inventory(artifact), encoding="utf-8")
    sums = "".join(f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n" for p in sorted(stage.iterdir()))
    (stage / "SHA256SUMS").write_text(sums, encoding="ascii")
    stage.rename(destination)
print("Unsigned local review bundle", destination)
