#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
npm ci --ignore-scripts --no-fund --no-audit
node -e 'const pkg = require("./node_modules/@carstenhammer/java-postscript/package.json");
  const expected = require("./package.json").dependencies[pkg.name];
  if (pkg.version !== expected) throw Error("Unexpected playground engine");
  console.log("Installed verified playground package",pkg.name,pkg.version)'
mkdir -p site/engine
cp -R node_modules/@carstenhammer/java-postscript/{LICENSE,THIRD_PARTY_NOTICES.md,licenses,dist,index.js,worker.js,package.json} site/engine/
# Older releases predate the optional navigation module.
navigation=node_modules/@carstenhammer/java-postscript/navigation.js
if [[ -f "$navigation" ]]; then
  cp "$navigation" site/engine/
else
  rm -f site/engine/navigation.js
fi
eps=node_modules/@carstenhammer/java-postscript/eps.js
if [[ -f "$eps" ]]; then cp "$eps" site/engine/; else rm -f site/engine/eps.js; fi
# The released npm archive supplies normal rendering. Debug mode uses this revision.
mkdir -p site/engine/debug
cp ../browser/eps.js site/engine/debug/
cp ../target/browser/{postscript.js,postscript.wasm,classes.wasm-runtime.js} site/engine/debug/
python3 - <<'PY'
from pathlib import Path
import re, json
examples = {key: Path('../examples/debugger', key+'.ps').read_text(encoding='ascii')
            for key in ('printer-clock','printer-configuration','interpreter-diagnostics')}
Path('site/engine/printer-examples.js').write_text('export default ' + json.dumps(examples) + ';\n')
source = Path('../src/main/java/io/github/carstenartur/postscript/Interpreter.java').read_text()
ops = re.findall(r'\b[A-Z][A-Z_0-9]*\("([^"]+)"\)', source.split('enum Opcode')[1].split('UNKNOWN("")')[0])
assert 'add' in ops and 'setrgbcolor' in ops
Path('site/engine/operators.js').write_text('export default ' + json.dumps(ops) + ';\n')
PY
python3 ../scripts/operator_catalog.py site/engine/operator-catalog.js
