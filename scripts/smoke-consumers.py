"""Use locally built release archives from clean consumer directories, fully offline."""
import argparse
import json
import os
import release_metadata
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--distribution", type=Path, default=root / "target/distribution")
args = parser.parse_args()
stage = args.distribution.resolve(strict=True)
version = ET.parse(root / "pom.xml").findtext("{*}version")
jar = (stage / f"java-postscript-{version}.jar").resolve(strict=True)
pkg = json.loads((root / "browser/package.json").read_text(encoding="utf-8"))
archive = pkg["name"].lstrip("@").replace("/", "-") + "-" + pkg["version"] + ".tgz"
tarball = (stage / archive).resolve(strict=True)
# Exercise the packaged version operator in all three engines.
program = f"version cvr 0 gt systemdict /productversion get ({version}) eq and {{ 16#5 5 90 40 rectfill }} if"

with tempfile.TemporaryDirectory() as folder:
    tmp = Path(folder)
    java, node = tmp / "java", tmp / "node"
    java.mkdir()
    node.mkdir()
    (java / "Render.java").write_text("""
import io.github.carstenartur.postscript.render.PortableSvg;
public final class Render {
    public static void main(String[] args) {
        System.out.print(PortableSvg.render(args[0],100000,0,0,100,50));
    }
}
""", encoding="utf-8")
    subprocess.run(["java", "-Xmx256m", "-Djava.awt.headless=true", "-cp",
                    stage / f"java-postscript-imageio-{version}-standalone.jar",
                    root / "java-postscript-imageio/integration/Standalone.java"],
                   cwd=java, timeout=90, check=True)
    cp = os.pathsep.join([str(jar)] + [str(stage / f"{m}-{release_metadata.CORE_VERSION}.jar")
                                        for m in release_metadata.CORE_MODULES])
    svg = subprocess.check_output(["java", "--class-path", cp, "Render.java", program],
                                  cwd=java, timeout=60, text=True)
    if "<path " not in svg:
        raise SystemExit("Missing path in Java output")
    (node / "package.json").write_text('{"private":true,"type":"module"}', encoding="utf-8")
    subprocess.run(["npm", "install", "--offline", "--ignore-scripts", "--no-audit",
                    "--no-fund", "--no-save", "--no-package-lock", "--cache", tmp / "cache",
                    tarball], cwd=node, check=True, timeout=90)
    (node / "render.mjs").write_text("""
import { readFile } from 'node:fs/promises';
import { strict as assert } from 'node:assert';
const [name, program] = process.argv.slice(2);
const {renderSvg, createWasmRenderer} = await import(name);
const options = {budget:100000, width:100, height:50};
const load = path => readFile(new URL(import.meta.resolve(name + path)));
assert.ok((await load('/worker')).length > 0);
const wasm = await createWasmRenderer(await load('/wasm'));
const svg = renderSvg(program, options);
assert.equal(wasm.renderSvg(program, options), svg);
process.stdout.write(svg);
""", encoding="utf-8")
    web = subprocess.check_output(["node", "render.mjs", pkg["name"], program],
                                  cwd=node, timeout=60, text=True)
    if svg != web:
        raise SystemExit("Java and npm consumer SVGs differ")
    print("Matched Java, installed JS and Wasm SVGs. Resolved worker and Wasm exports.")
