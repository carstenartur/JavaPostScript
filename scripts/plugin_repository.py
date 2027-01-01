"""Stage the thin plugin repository from a verified GitHub release."""
import hashlib
from pathlib import Path
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
GROUP = 'io.github.carstenartur'
NS = 'http://maven.apache.org/POM/4.0.0'
ET.register_namespace('', NS)


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)
    for alg in ('md5', 'sha1', 'sha256', 'sha512'):
        checksum = hashlib.new(alg, data, usedforsecurity=False).hexdigest()
        path.with_name(path.name + '.' + alg).write_text(checksum + '\n', encoding='ascii')


def pom(module, version, base):
    plugin = ET.parse(ROOT / module / 'pom.xml')
    assert plugin.findtext('{*}version') == version and plugin.findtext('{*}artifactId') == module
    project = ET.Element(f'{{{NS}}}project')
    for key, value in [('modelVersion', '4.0.0'), ('groupId', GROUP), ('artifactId', module),
                       ('version', version), ('name', plugin.findtext('{*}name')),
                       ('description', plugin.findtext('{*}name') + ' for the Java 25 interpreter')]:
        ET.SubElement(project, f'{{{NS}}}' + key).text = value
    for key in ('url', 'licenses', 'developers', 'scm', 'repositories'):
        project.append(base.find('{*}' + key))
    dependencies = ET.SubElement(project, f'{{{NS}}}dependencies')
    for dep in plugin.findall('{*}dependencies/{*}dependency'):
        if dep.findtext('{*}scope') != 'test':
            dependencies.append(dep)
    ET.indent(project)
    return ET.tostring(project, encoding='UTF-8', xml_declaration=True)


def classifier(folder, license_bytes):
    from io import BytesIO
    out = BytesIO()
    with ZipFile(out, 'w') as archive:
        archive.writestr(ZipInfo('META-INF/LICENSE'), license_bytes)
        archive.writestr(ZipInfo('META-INF/NOTICE'), (ROOT / 'NOTICE').read_bytes())
        for path in sorted(folder.rglob('*')):
            if path.is_file():
                archive.writestr(ZipInfo(path.relative_to(folder).as_posix()), path.read_bytes(),
                                 compress_type=ZIP_DEFLATED)
    return out.getvalue()


def stage(release, output):
    if output.exists():
        raise SystemExit('Use a new directory to avoid overwriting existing releases')
    base = ET.parse(ROOT / 'pom.xml')
    version = base.findtext('{*}version')
    sums = (release / 'SHA256SUMS').read_text().splitlines()
    # Thin plugins need the corresponding interpreter and its dependency metadata.
    artifact = base.findtext('{*}artifactId')
    for ext in ('.jar', '.pom', '-sources.jar', '-javadoc.jar'):
        name = f'{artifact}-{version}{ext}'
        data = (release / name).read_bytes()
        if hashlib.sha256(data).hexdigest() + '  ' + name not in sums:
            raise SystemExit('Interpreter checksum mismatch')
        write(output / GROUP.replace('.', '/') / artifact / version / name, data)
    for module in ('java-postscript-imageio', 'java-postscript-fop'):
        stem = module + '-' + version
        directory = output / GROUP.replace('.', '/') / module
        jar = (release / (stem + '.jar')).read_bytes()
        if hashlib.sha256(jar).hexdigest() + '  ' + stem + '.jar' not in sums:
            raise SystemExit('Plugin checksum mismatch')
        write(directory / version / (stem + '.jar'), jar)
        write(directory / version / (stem + '.pom'), pom(module, version, base))
        with tempfile.TemporaryDirectory() as tmp:
            src, docs = Path(tmp) / 'src', Path(tmp) / 'api'
            sources = ROOT / module / "src/main/java"
            for source in sources.rglob('*.java'):
                path = src / source.relative_to(sources)
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(source.read_bytes())
            cp = (ROOT / module / 'target/deps.txt').read_text().strip()
            subprocess.run(['javadoc', '-quiet', '-Werror', '-notimestamp', '-Xdoclint:all,-missing',
                            '-classpath', cp, '-d', docs,
                            *(p for p in sorted(src.rglob('*.java')))], check=True)
            for kind, folder in [('sources', src), ('javadoc', docs)]:
                write(directory / version / f'{stem}-{kind}.jar', classifier(folder, (ROOT / 'LICENSE').read_bytes()))
        write(directory / 'maven-metadata.xml', f"""<?xml version="1.0" encoding="UTF-8"?>
<metadata>
  <groupId>{GROUP}</groupId>
  <artifactId>{module}</artifactId>
  <versioning>
    <latest>{version}</latest>
    <release>{version}</release>
    <versions><version>{version}</version></versions>
  </versioning>
</metadata>
""".encode())


if __name__ == '__main__':
    stage(Path(sys.argv[1]), Path(sys.argv[2]))
