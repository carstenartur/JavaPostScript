# SPDX-License-Identifier: MIT
"""Compile the same interpreter for Java 21 with the portable RGB path."""
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET

root = ET.parse('pom.xml')
version = root.findtext('{*}properties/{*}document.version')
adapter = Path('java-postscript-imageio/src/main')
target = Path('fiji/target')
if target.exists():
    shutil.rmtree(target)
src = target / 'sources'
# Run just the shared metadata generator. Fiji compiles from a clean source
# tree on JDK 21, independently of any previous browser or JVM build.
subprocess.run(['mvn', '-B', '-ntp', 'antrun:run@build-identity'], check=True)
identity = Path('target/generated-sources/identity')
for folder in [Path('src/main/java'), identity, adapter / 'java', Path('fiji/java')]:
    shutil.copytree(folder, src, dirs_exist_ok=True)
shutil.copyfile('fiji/VectorRgb.java', src / 'io/github/carstenartur/postscript/render/VectorRgb.java')
resources = target / 'resources'
(resources / 'META-INF').mkdir(parents=True)
for name in ('LICENSE', 'NOTICE'):
    shutil.copyfile(name, resources / 'META-INF' / name)
# Deliberately omit the automatic ImageIO service descriptor.
menu = (adapter / 'resources/plugins.config').read_text(encoding='utf-8')
menu += 'File>Import, "Isolated PostScript or EPS...", io.github.carstenartur.postscript.imageio.IsolatedImporter\n'
(resources / 'plugins.config').write_text(menu.replace('io.github.carstenartur.', 'jpsfiji.'), encoding='utf-8')
subprocess.run(['mvn','-B','-ntp','-f','fiji/pom.xml','-Ddocument.version=' + version,'package'], check=True)
