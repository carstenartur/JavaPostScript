"""Check locally built JavaPostScript JAR and npm payloads before distribution."""
from pathlib import Path
import hashlib
import json
import tarfile
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
browser = root / "browser"
package = json.loads((browser / "package.json").read_text())
pom = ET.parse(root / "pom.xml")
version = pom.findtext("{*}version")
jar = root / "target" / f"java-postscript-{version}.jar"
archive = browser / (package["name"].lstrip("@").replace("/", "-") + "-" +
                     package["version"] + ".tgz")
license_bytes = (root / "LICENSE").read_bytes()
with zipfile.ZipFile(jar) as z:
    if z.read("META-INF/LICENSE") != license_bytes:
        raise SystemExit("Incorrect JAR license")
    if z.read("META-INF/NOTICE") != (root / "NOTICE").read_bytes():
        raise SystemExit("Incorrect command list notice")
    metadata = "META-INF/maven/io.github.carstenartur/java-postscript/"
    allowed = {"META-INF/LICENSE", "META-INF/NOTICE", "META-INF/MANIFEST.MF", metadata+"pom.xml", metadata+"pom.properties"}
    # Maven records the optional compile-time module alongside the classes.
    if z.read("META-INF/jpms.args").splitlines() != [b"--add-modules", b"jdk.incubator.vector"]:
        raise SystemExit("Unexpected compiler module arguments")
    allowed.add("META-INF/jpms.args")
    for provider in ("analysis.PrintInput", "spi.DocumentInput"):
        service = "META-INF/services/io.github.carstenartur.document." + provider
        if z.read(service) != (root / "src/main/resources" / service).read_bytes():
            raise SystemExit("Incorrect PostScript input provider")
        allowed.add(service)
    if z.read(metadata+"pom.xml") != (root / "pom.xml").read_bytes():
        raise SystemExit("Stale JAR metadata")
    if len(set(z.namelist())) != len(z.namelist()):
        raise SystemExit("Duplicate JAR member")
    if "io/github/carstenartur/postscript/Interpreter.class" not in z.namelist():
        raise SystemExit("Missing interpreter")
    for entry in z.namelist():
        if not (entry.endswith("/") or entry in allowed or
                (entry.startswith("io/github/carstenartur/postscript/") and entry.endswith(".class"))):
            raise SystemExit("Unexpected JAR entry: " + entry)
expected = {"package.json", "LICENSE", "README.md", "THIRD_PARTY_NOTICES.md",
            "index.js", "navigation.js", "eps.js", "eps-only.js", "eps.d.ts", "index.d.ts", "worker.js", "dist/postscript.js",
            "dist/postscript.wasm", "dist/classes.wasm-runtime.js",
            "licenses/Apache-2.0.txt", "licenses/JZlib.txt",
            "licenses/Joda-Time-NOTICE.txt", "licenses/TeaVM-attributions.txt"}
with tarfile.open(archive, "r:gz") as t:
    for member in t:
        if not member.isfile() or not member.name.startswith("package/"):
            raise SystemExit("Unexpected archive member: " + member.name)
        name = member.name[len("package/"):]
        if name not in expected:
            raise SystemExit("Unexpected or duplicate package member: " + name)
        expected.remove(name)
        data = license_bytes if name == "LICENSE" else (browser / name).read_bytes()
        if name.startswith("dist/") and data != (root / "target/browser" / Path(name).name).read_bytes():
            raise SystemExit("Packaged browser engine differs from TeaVM output: " + name)
        if not data or t.extractfile(member).read() != data:
            raise SystemExit("Missing or stale packaged data: " + name)
    if expected:
        raise SystemExit("Missing package members: " + repr(sorted(expected)))
for path in (jar, archive):
    print(hashlib.sha256(path.read_bytes()).hexdigest(), path.name)
