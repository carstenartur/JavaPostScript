#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
npm ci --ignore-scripts --no-fund --no-audit
mkdir -p site/engine
cp -R node_modules/@carstenhammer/java-postscript/{LICENSE,THIRD_PARTY_NOTICES.md,licenses,dist,index.js,worker.js,package.json} site/engine/
