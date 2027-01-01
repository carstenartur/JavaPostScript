#!/usr/bin/env bash
# Run after building and installing the matching interpreter in this checkout.
set -euo pipefail
classpath=(org.apache.maven.plugins:maven-dependency-plugin:3.11.0:build-classpath -Dmdep.outputFile=target/deps.txt)
for plugin in fop imageio; do
  mvn -B -ntp -f "java-postscript-$plugin/pom.xml" clean install "${classpath[@]}"
done

# Resolve both thin adapters as an application would, outside the interpreter project.
version=$(python3 -c 'import xml.etree.ElementTree as ET; print(ET.parse("pom.xml").findtext("{*}version"))')
mvn -B -ntp -f examples/plugin-consumer/pom.xml "-Djps.version=$version" clean compile "${classpath[@]}"
python3 scripts/check-document-runtime.py
(
  cd examples/plugin-consumer/target
  java -Djava.awt.headless=true -cp "classes:$(cat deps.txt)" Consumer
)
java -Xmx256m -Djava.awt.headless=true -cp "java-postscript-imageio/target/java-postscript-imageio-$version-standalone.jar" \
  java-postscript-imageio/integration/Standalone.java

bash examples/debugger/smoke.sh
