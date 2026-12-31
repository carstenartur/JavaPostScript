#!/usr/bin/env bash
# Exercise the installed importer in the Fiji distribution using the project's JDK.
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
url=https://downloads.imagej.net/fiji/latest/fiji-latest-linux64-jdk.zip
curl -fsSL --max-time 30 "$url.sha256" -o "$tmp/checksum"
curl -fsSL --max-time 420 "$url" -o "$tmp/fiji.zip"
echo "$(cut -c1-64 "$tmp/checksum")  $tmp/fiji.zip" | sha256sum -c -
cat "$tmp/checksum"
unzip -q "$tmp/fiji.zip" -d "$tmp"
jar=$(find "$tmp" -path '*/jars/ij-1*.jar' -print -quit)
test -n "$jar"
app=$(dirname "$(dirname "$jar")")
ls "$app"/jars/fiji*.jar
cp java-postscript-imageio/target/java-postscript-imageio-*-standalone.jar "$app/plugins/JavaPostScript_ImageIO.jar"
fixture="$PWD/java-postscript-imageio/integration"
mkdir "$tmp/classes" "$tmp/home"
cd "$app"
cp="$tmp/classes:jars/*:jars/linux64/*:plugins/*"
javac -proc:none -d "$tmp/classes" -cp "$cp" "$fixture/MenuTest.java" "$fixture/FijiTest.java"
timeout 150s xvfb-run -a java -Xmx2g --add-opens=java.base/java.lang=ALL-UNNAMED \
  --add-opens=java.base/java.util=ALL-UNNAMED -Duser.home="$tmp/home" -Dij.dir="$app" \
  -Dplugins.dir="$app" -Dimagej.dir="$app" -Dscijava.log.level=warn \
  -cp "$cp" FijiTest "$fixture/pages.ps" | tee "$tmp/report"
test "$(grep -c '^PASS ' "$tmp/report")" = 2
