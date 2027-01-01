"""Verify staged release candidates in a temporary directory, without registry access."""
import argparse
import os
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import tempfile
import zipfile
import release_metadata

release_metadata.check()

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--srgb", type=Path, required=True)
parser.add_argument("--verapdf", default="verapdf")
parser.add_argument("--browser", action="store_true", help="compare the unpacked browser engines with Ghostscript")
parser.add_argument("--compare-with", type=Path, help="directory of a second independently staged build")
options = parser.parse_args()
root = Path(__file__).resolve().parents[1]
stage = root / "target/distribution"
pom, = stage.glob("*.pom")
npm, = stage.glob("*.tgz")
binary = pom.with_suffix(".jar")
sources = stage / f"{pom.stem}-sources.jar"
docs = stage / f"{pom.stem}-javadoc.jar"
version = release_metadata.POM.findtext("{*}version")
plugins = [stage / f"{module}-{version}{suffix}.jar" for module in release_metadata.PLUGINS
           for suffix in ("", "-standalone")]
products = [binary, npm, *plugins]
boms = [artifact.with_suffix(".cdx.json") for artifact in products]
dependencies = [stage / jar.name for jar in release_metadata.core_jars()]
files = sorted([pom, sources, docs, *products, *boms, *dependencies])
for origin, staged in zip(release_metadata.core_jars(), dependencies, strict=True):
    if staged.read_bytes() != origin.read_bytes():
        raise SystemExit(f"Document Core binary differs from resolved release: {origin.name}")
deps = os.pathsep.join(map(str, dependencies))
if sorted(stage.iterdir()) != sorted(files + [stage / "SHA256SUMS"]) or any(p.is_symlink() for p in stage.iterdir()):
    raise SystemExit("Unexpected release inventory")
for artifact, bom in zip(products, boms, strict=True):
    if bom.read_text(encoding="utf-8") != release_metadata.inventory(artifact):
        raise SystemExit(f"SBOM mismatch for {artifact.name}")
expected = "".join(f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n" for p in files)
if expected != (stage / "SHA256SUMS").read_text(encoding="ascii"):
    raise SystemExit("Release checksum mismatch")
if options.compare_with:
    other = options.compare_with.resolve(strict=True)
    if other.samefile(stage):
        raise SystemExit("Expected an independent build directory")
    if sorted(p.name for p in other.iterdir()) != sorted(p.name for p in stage.iterdir()):
        raise SystemExit("Different build inventories")
    for path in stage.iterdir():
        candidate = other / path.name
        if candidate.is_symlink() or not candidate.is_file() or candidate.samefile(path) or candidate.read_bytes() != path.read_bytes():
            raise SystemExit(f"Independent build differs for {path.name}")
    print("Both staged builds are byte-identical", flush=True)
if pom.read_bytes() != (root / "pom.xml").read_bytes():
    raise SystemExit("Release POM differs from checkout")
for plugin in plugins:
    module, = (name for name in release_metadata.PLUGINS if plugin.name.startswith(name + "-"))
    if (root / module / "target" / plugin.name).read_bytes() != plugin.read_bytes():
        raise SystemExit(f"Staged plugin differs from build: {module}")
for package in (binary, npm):
    built = (root / ("browser" if package == npm else "target") / package.name)
    if built.read_bytes() != package.read_bytes():
        raise SystemExit("Staged package differs from build")
subprocess.run([sys.executable, root / "scripts/check-distribution.py"], check=True)
with tempfile.TemporaryDirectory() as folder:
    tmp = Path(folder)
    with zipfile.ZipFile(sources) as archive:
        originals = {p.relative_to(base).as_posix(): p
                     for base in (root / "src/main/java",)
                     for p in base.rglob("*.java")}
        expected_sources = set(originals)
        expected_sources.update(("META-INF/LICENSE", "META-INF/NOTICE"))
        if archive.read("META-INF/NOTICE") != (root / "NOTICE").read_bytes():
            raise SystemExit("Incorrect command list notice")
        if sorted(archive.namelist()) != sorted(expected_sources) or archive.read("META-INF/LICENSE") != (root / "LICENSE").read_bytes():
            raise SystemExit("Incorrect source inventory or license")
        source_files = []
        for member in archive.namelist():
            if member in ("META-INF/LICENSE", "META-INF/NOTICE"):
                continue
            if not member.startswith("io/github/carstenartur/postscript/") or ".." in member.split("/") or not member.endswith(".java"):
                raise SystemExit("Unexpected source entry")
            if archive.read(member) != originals[member].read_bytes():
                raise SystemExit("Source differs from checkout")
            source_files.append(archive.extract(member, tmp))
    subprocess.run(["javac", "-g", "-proc:none", "-encoding", "UTF-8", "--release", "25", "-cp", deps, "--add-modules", "jdk.incubator.vector", "-d", "classes", *source_files],
                   check=True, cwd=tmp, timeout=120)
    with zipfile.ZipFile(binary) as archive:
        classes = {file.relative_to(tmp / "classes").as_posix() for file in (tmp / "classes").rglob("*.class")}
        if classes != {name for name in archive.namelist() if name.endswith(".class")}:
            raise SystemExit("Compiled class inventory differs from binary JAR")
        for name in sorted(classes):
            if (tmp / "classes" / name).read_bytes() != archive.read(name):
                raise SystemExit(f"Bytecode differs for {name}. Check the compiler version and build flags.")
    for artifact in [binary, *plugins, docs]:
        with zipfile.ZipFile(artifact) as archive:
            for name in ("LICENSE", "NOTICE"):
                if archive.read("META-INF/" + name) != (root / name).read_bytes():
                    raise SystemExit(f"Incorrect {name} in {artifact.name}")
    with zipfile.ZipFile(docs) as archive:
        if "index.html" not in archive.namelist() or archive.testzip() is not None:
            raise SystemExit("Invalid API archive")
    print("Verified", len(source_files), "sources and", len(classes), "byte-identical class files", flush=True)
    with tarfile.open(npm, "r:gz") as archive:
        archive.extractall(tmp, filter="data")
    shutil.copyfile(root / "browser/test.mjs", tmp / "package/test.mjs")
    subprocess.run(["node", "--test", "test.mjs"], cwd=tmp / "package", check=True, timeout=120)
    if options.browser:
        env = dict(os.environ, POSTSCRIPT_TEST_PACKAGE=str(tmp / "package"), POSTSCRIPT_GS_REFERENCE="1")
        subprocess.run(["node", "test-browser.mjs"], cwd=root / "browser", env=env, check=True, timeout=180)
    subprocess.run([sys.executable, root / "scripts/verify-pdfa.py", "--srgb", options.srgb.resolve(strict=True),
                    "--verapdf", options.verapdf, "--classpath", os.pathsep.join((str(binary), deps))], cwd=tmp, check=True, timeout=300)
