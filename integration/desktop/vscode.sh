#!/usr/bin/env bash
# Use an isolated profile, an installed VSIX and a separate test extension.
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -fsSL --max-time 180 https://update.code.visualstudio.com/latest/linux-x64/stable -o "$tmp/editor.tar.gz"
tar -xzf "$tmp/editor.tar.gz" --strip-components=1 -C "$tmp"
export PS_EXTENSIONS="$tmp/extensions" PS_REPORT="$tmp/result"
export PS_FIXTURE="$PWD/java-postscript-imageio/integration/pages.ps"
args=(--user-data-dir="$tmp/profile" --extensions-dir="$PS_EXTENSIONS" --disable-telemetry --disable-workspace-trust)
"$tmp/bin/code" "${args[@]}" --install-extension "$PWD/target/java-postscript-debugger.vsix"
timeout 120s xvfb-run -a "$tmp/code" "${args[@]}" --disable-gpu --no-sandbox --skip-welcome --skip-release-notes \
  --extensionDevelopmentPath="$PWD/integration/desktop" --extensionTestsPath="$PWD/integration/desktop/test.js"
test -s "$PS_REPORT"
cat "$PS_REPORT"
