"""Offline publication metadata and CycloneDX inventories of shipped software."""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
POM = ET.parse(ROOT / "pom.xml")
PACKAGE = json.loads((ROOT / "browser/package.json").read_text())
URL = "https://github.com/carstenartur/JavaPostScript"
ORCID = "https://orcid.org/0009-0005-1047-6381"
PROJECT_DOI = "10.5281/zenodo.25680025"
PLUGINS = ("java-postscript-fop", "java-postscript-imageio")
GROUP = "io.github.carstenartur"
CORE_VERSION = POM.findtext("{*}properties/{*}document.version")
CORE_MODULES = tuple("document-" + suffix for suffix in
                     ("core", "render", "pdf", "svg", "desktop", "analysis", "print"))
AUTHOR = "Carsten Hammer"
TITLE = "JavaPostScript"
DESCRIPTION = "Java 25 interpreter for rendering EPS and PostScript on the JVM and in browsers."


def encoded(data):
    return json.dumps(data, indent=2, ensure_ascii=False) + "\n"


def metadata():
    yield "CITATION.cff", f"""cff-version: 1.2.0
message: Cite the project DOI for general use. For reproducible results, cite the DOI of the release you used or identify the exact commit.
type: software
title: {TITLE}
abstract: {DESCRIPTION}
authors:
  - family-names: Hammer
    given-names: Carsten
    orcid: "{ORCID}"
doi: "{PROJECT_DOI}"
repository-code: "{URL}"
license: MIT
"""
    yield ".zenodo.json", encoded(dict(title=TITLE, description=DESCRIPTION, upload_type="software",
        license="MIT", creators=[dict(name="Hammer, Carsten", orcid=ORCID.split("/")[-1])],
        keywords=["PostScript", "EPS", "Java", "WebAssembly"],
        related_identifiers=[
            dict(identifier="10.5281/zenodo.25870650", relation="requires",
                 scheme="doi", resource_type="software"),
            dict(identifier=URL + "/blob/main/docs/USER_GUIDE.md", relation="isDocumentedBy",
                 scheme="url", resource_type="publication-softwaredocumentation"),
        ]))
    yield "codemeta.json", encoded({
        "@context": "https://doi.org/10.5063/schema/codemeta-2.0", "@type": "SoftwareSourceCode",
        "identifier": f"https://doi.org/{PROJECT_DOI}",
        "name": TITLE, "description": DESCRIPTION, "codeRepository": URL,
        "license": "https://spdx.org/licenses/MIT", "programmingLanguage": ["Java", "JavaScript"],
        "author": [{"@type": "Person", "@id": ORCID, "givenName": "Carsten", "familyName": "Hammer"}]})


def check(write=False):
    for name, content in metadata():
        if write:
            (ROOT / name).write_text(content, encoding="utf-8")
        if (ROOT / name).read_text(encoding="utf-8") != content:
            raise SystemExit(f"Stale {name}. Review scripts/release_metadata.py and regenerate with --write")
    version = POM.findtext("{*}version")
    # The quality workflow runs this on every change. Stable 1.0 versions
    # additionally require the reviewed conformance matrix.
    audit = [sys.executable, str(ROOT / "scripts/audit-plrm.py")]
    if re.fullmatch(r"1\.0(?:\.\d+)?(?:\+.*)?", version):
        audit.append("--require-1-0")
    subprocess.run(audit, check=True, stdout=subprocess.DEVNULL)
    for name in ("audit_level12.py", "reference_links.py"):
        subprocess.run([sys.executable, str(ROOT / "scripts" / name)], check=True,
                       stdout=subprocess.DEVNULL)
    for module in PLUGINS:
        descriptor = ET.parse(ROOT / module / "pom.xml")
        if descriptor.findtext("{*}version") != version or descriptor.findtext("{*}artifactId") != module:
            raise SystemExit(f"Stale plugin coordinates for {module}")
    lock = json.loads((ROOT / "browser/package-lock.json").read_text())
    if PACKAGE["version"] != lock["version"] or PACKAGE["version"] != lock["packages"][""]["version"]:
        raise SystemExit("npm package and lockfile versions differ")
    if not version.endswith("-SNAPSHOT") and version != PACKAGE["version"]:
        raise SystemExit("Release versions differ between Maven and npm")
    developer = POM.find("{*}developers/{*}developer")
    if (developer.findtext("{*}url") != ORCID or developer.findtext("{*}name") != AUTHOR or
            PACKAGE["author"] != f"{AUTHOR} ({ORCID})" or PACKAGE["license"] != "MIT" or
            POM.findtext("{*}licenses/{*}license/{*}name") != "MIT License" or
            PACKAGE["repository"]["url"] != f"git+{URL}.git" or POM.findtext("{*}scm/{*}url") != URL):
        raise SystemExit("Check publication identity, license and repository links")
    check_core()
    if any(PACKAGE.get(key) for key in ("dependencies", "optionalDependencies", "bundledDependencies", "peerDependencies")):
        raise SystemExit("Review changed runtime dependencies before staging")


def check_core():
    if not CORE_VERSION or not re.fullmatch(r"[0-9]+[.][0-9]+[.][0-9]+(?:-alpha[.][0-9]+)?", CORE_VERSION):
        raise SystemExit("Require a fixed Document Core release")
    bom, = POM.findall("{*}dependencyManagement/{*}dependencies/{*}dependency")
    if (bom.findtext("{*}groupId"), bom.findtext("{*}artifactId"), bom.findtext("{*}version"),
            bom.findtext("{*}type"), bom.findtext("{*}scope")) != (
            GROUP, "document-bom", "${document.version}", "pom", "import"):
        raise SystemExit("Invalid Document Core BOM")
    deps = [(d.findtext("{*}groupId"), d.findtext("{*}artifactId"), d.findtext("{*}version"))
            for d in POM.findall("{*}dependencies/{*}dependency") if d.findtext("{*}scope") != "test"]
    if sorted(deps) != sorted((GROUP, name, None) for name in CORE_MODULES):
        raise SystemExit("Review changed runtime dependencies before staging")


def core_jars():
    jars = tuple(Path(part).resolve(strict=True) for part in
                 (ROOT / "target/core.cp").read_text().strip().split(os.pathsep))
    if sorted(p.name for p in jars) != sorted(f"{name}-{CORE_VERSION}.jar" for name in CORE_MODULES):
        raise SystemExit("Unexpected Document Core class path")
    return jars


def core_classpath():
    return os.pathsep.join(map(str, core_jars()))


def component(group, name, version, license_id, ecosystem="maven"):
    purl = f"pkg:{ecosystem}/{group.replace('@', '%40')}/{name}@{version}"
    return {"type": "library", "group": group, "name": name, "version": version,
            "bom-ref": purl, "purl": purl, "licenses": [{"license": {"id": license_id}}]}


def inventory(path):
    components = []
    edges = {}
    if path.suffix == ".jar":
        product = component(POM.findtext("{*}groupId"), POM.findtext("{*}artifactId"),
                            POM.findtext("{*}version"), "MIT")
        interpreter = product
        for module in PLUGINS:
            if path.stem.removesuffix("-standalone") == f"{module}-{interpreter['version']}":
                product = component(interpreter["group"], module, interpreter["version"], "MIT")
                if path.stem.endswith("-standalone"):
                    product["purl"] += "?classifier=standalone"
                    product["bom-ref"] = product["purl"]
                components.append(interpreter)
                edges[product["purl"]] = [interpreter["purl"]]
        edges[interpreter["purl"]] = []
    elif path.suffix == ".tgz":
        product = component(*PACKAGE["name"].split("/"), PACKAGE["version"], "MIT", "npm")
        version = POM.findtext(".//{*}teavm.version")
        notices = (ROOT / "browser/THIRD_PARTY_NOTICES.md").read_text()
        components = [component("org.teavm", "teavm-classlib", version, "Apache-2.0"),
                      component("com.jcraft", "jzlib", "1.1.3", "BSD-3-Clause"),
                      component("joda-time", "joda-time", "2.12.2", "Apache-2.0")]
        for item in components:
            if item["version"] not in notices:
                raise SystemExit("Review browser notices and SBOM versions")
        runtime = {"type": "library", "name": "TeaVM generated runtime", "version": version,
                   "bom-ref": "teavm-runtime", "licenses": [{"license": {"id": "Apache-2.0"}}]}
        components.append(runtime)
        lib, zlib, joda, runtime_id = [c["bom-ref"] for c in components]
        edges = {product["purl"]: [lib, runtime_id], lib: [zlib, joda], zlib: [], joda: [], runtime_id: []}
        product["description"] = "Conservative input inventory. Tree shaking may remove classes. See THIRD_PARTY_NOTICES.md."
    else:
        raise ValueError(path)
    owner = interpreter if path.suffix == ".jar" else product
    for name in CORE_MODULES:
        core = component(GROUP, name, CORE_VERSION, "MIT")
        core["externalReferences"] = [{"type": "vcs", "url":
            "https://github.com/carstenartur/document-core"}]
        components.append(core)
        edges[owner["purl"]].append(core["bom-ref"])
        edges[core["bom-ref"]] = []
    product["hashes"] = [{"alg": "SHA-256", "content": hashlib.sha256(path.read_bytes()).hexdigest()}]
    product["authors"] = [{"name": AUTHOR}]
    product["externalReferences"] = [{"type": "vcs", "url": URL}]
    return encoded({"bomFormat": "CycloneDX", "specVersion": "1.6", "version": 1,
                    "metadata": {"component": product}, "components": components,
                    "dependencies": [{"ref": key, "dependsOn": deps} for key, deps in edges.items()]})


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="regenerate citation files")
    check(parser.parse_args().write)
