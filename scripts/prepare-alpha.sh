#!/usr/bin/env bash
# Run in a fresh checkout with JDK 25, Node 24 and Playwright Chromium.
set -euo pipefail
version=${1:?expected a release version}
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+-alpha\.[0-9]+$ ]]
grep -Fxq "# JavaPostScript $version" docs/RELEASE-NOTES.md
jq -e --arg v "$version" '.name == "@carstenhammer/java-postscript" and .version == $v and
    .repository.url == "git+https://github.com/carstenartur/JavaPostScript.git"' browser/package.json
python3 scripts/release_metadata.py
python3 scripts/check-document-core.py
python3 -c 'import sys, xml.etree.ElementTree as ET; sys.exit(ET.parse("pom.xml").findtext("{*}version") != sys.argv[1])' "$version"
mvn -B -ntp install
bash scripts/build-plugins.sh
mvn -B -ntp -Pbrowser -DskipTests package
(
  cd browser
  npm ci --ignore-scripts
  npm run copy
  npm test
  npm pack --ignore-scripts
  if [[ -z "${CHROMIUM_EXECUTABLE:-}" ]]; then
    ./node_modules/.bin/playwright install --with-deps chromium
  fi
)
python3 scripts/prepare-distribution.py
python3 scripts/smoke-consumers.py
stage=target/distribution
archive="carstenhammer-java-postscript-$version.tgz"
(cd "$stage" && sha256sum -c SHA256SUMS)
tar -xzf "$stage/$archive" -C target
POSTSCRIPT_TEST_PACKAGE="$PWD/target/package" node browser/test-browser.mjs
