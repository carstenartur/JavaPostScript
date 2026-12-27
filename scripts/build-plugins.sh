#!/usr/bin/env bash
# Run after building and installing the matching interpreter in this checkout.
set -euo pipefail
for plugin in fop imageio; do
  mvn -B -ntp -f "java-postscript-$plugin/pom.xml" clean verify
done
