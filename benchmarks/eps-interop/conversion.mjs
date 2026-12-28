// Public adapters only. Each process owns one warmed engine and one fixture.
import {createHash} from 'node:crypto';
import {readFileSync, writeFileSync} from 'node:fs';
import {join} from 'node:path';
import {createInterface} from 'node:readline';
import {pathToFileURL} from 'node:url';

const [name, fixture, runtime, output] = process.argv.slice(2);
const source = readFileSync(fixture);
const reply = data => process.stdout.write('sample ' + JSON.stringify(data) + '\n');

async function load() {
  if (name === 'JavaPostScript') {
    const {convertEpsToPdf} = await import('../../browser/index.js');
    if (typeof convertEpsToPdf !== 'function') throw new Error('Missing EPS-to-PDF adapter');
    return bytes => convertEpsToPdf(bytes, {engine: 'wasm'});
  }
  if (name !== 'WasmTex') throw new Error('Unknown converter');
  const url = file => pathToFileURL(join(runtime, file)).href;
  const {loadEpsConverter} = await import(url('dist/index.js'));
  const wasm = await WebAssembly.compile(readFileSync(join(runtime, 'assets/stet_bg.wasm')));
  const converter = await loadEpsConverter(url('assets/stet.js'), wasm);
  const signal = new AbortController().signal;
  return bytes => converter.convert({bytes, signal});
}

const convert = await load();
const commands = createInterface({input: process.stdin, terminal: false});
reply({ready: true});
for await (const command of commands) {
  try {
    const bytes = new Uint8Array(source);
    const start = process.hrtime.bigint();
    const before = process.cpuUsage();
    const pdf = await convert(bytes);
    const cpu = process.cpuUsage(before);
    const wallUs = Number(process.hrtime.bigint() - start) / 1000;
    if (!(pdf instanceof Uint8Array) || pdf.length < 8 || pdf.length > 32 * 1024 * 1024 ||
        String.fromCharCode(...pdf.subarray(0, 5)) !== '%PDF-') throw new Error('Invalid PDF payload');

    // Keep every distinct timed output so a changing result cannot escape validation.
    const sha256 = createHash('sha256').update(pdf).digest('hex');
    if (command === 'measure') writeFileSync(join(output, sha256 + '.pdf'), pdf);
    reply({cpuUs: cpu.user + cpu.system, wallUs, bytes: pdf.length, sha256,
           maxRssKiB: process.resourceUsage().maxRSS});
  } catch (error) {
    reply({error: String(error?.message ?? error).slice(0, 200)});
    break;
  }
}
