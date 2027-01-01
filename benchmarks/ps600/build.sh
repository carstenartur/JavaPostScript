#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Keep the benchmark classes outside production artifacts and Maven test discovery.
set -euo pipefail
: "${JAVA_HOME:?Set JAVA_HOME to JDK 25}"
target=$(realpath -m "${1:?Supply a new build directory}")
mkdir "$target"
mkdir "$target/classes"
cd "$(dirname "$0")/../.."
mvn -B -ntp -Pbrowser generate-sources dependency:copy-dependencies \
  "-DoutputDirectory=$target/lib" -DincludeScope=compile \
  -DincludeArtifactIds=document-analysis,document-core,document-desktop,document-pdf,document-print,document-render,document-svg,teavm-jso,teavm-core
cp -R src/main/resources/. "$target/classes/"
find src/main/java src/browser/java target/browser-build/generated-sources/identity -name '*.java' -print | LC_ALL=C sort > "$target/sources"
"$JAVA_HOME/bin/javac" --release 25 -proc:none --add-modules jdk.incubator.vector \
  -Xlint:all,-incubating -Werror -cp "$target/lib/*" -d "$target/classes" \
  @"$target/sources" benchmarks/ps600/Ppm600.java
