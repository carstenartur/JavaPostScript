#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
file=eclipse-SDK-4.38-linux-gtk-x86_64.tar.gz
if [[ $# == 1 ]]; then
    cp "$1" "$tmp/sdk.tgz"
else
    curl -fsSL --max-time 240 "https://archive.eclipse.org/eclipse/downloads/drops4/R-4.38-202512010920/$file" -o "$tmp/sdk.tgz"
fi
echo "571f269d1f352a98a46598a43706870b3f8a11f59ddc9be4cdff40e8285cd131  $tmp/sdk.tgz" | sha256sum --check
tar xzf "$tmp/sdk.tgz" -C "$tmp"
sdk=$tmp/eclipse
plugin=integration/desktop/eclipse
cp=$(find "$sdk/plugins" -name '*.jar' ! -name '*.source_*' -print | paste -sd:)
javac -proc:none --release 25 -cp "$cp" -d "$tmp/classes" "$plugin/WorkbenchTest.java"
bundle=test.jps.desktop_1.0.0.jar
jar cfm "$sdk/plugins/$bundle" "$plugin/MANIFEST.MF" -C "$tmp/classes" . -C "$plugin" plugin.xml
echo "test.jps.desktop,1.0.0,plugins/$bundle,4,false" >> "$sdk/configuration/org.eclipse.equinox.simpleconfigurator/bundles.info"
export PS_REPORT="$tmp/result" PS_EXAMPLE="$PWD/examples/debugger"
export PS_CP="$PWD/target/classes:$(cat target/core.cp)"
javac -proc:none --release 25 -g -cp "$PS_CP" -d "$tmp/app" "$PS_EXAMPLE/src/main/java/example/DebugConsole.java"
export PS_CLASS="$tmp/app/example/DebugConsole.class"
timeout 180s xvfb-run -a "$sdk/eclipse" -vm "$JAVA_HOME/bin/java" -data "$tmp/workspace" \
    -clean -consoleLog -nosplash -noFirstRun -vmargs -Xmx1g -Duser.home="$tmp" \
    || { tail -100 "$tmp/workspace/.metadata/.log" || true; exit 1; }
grep '^PASS Eclipse' "$PS_REPORT"
cat "$PS_REPORT"
