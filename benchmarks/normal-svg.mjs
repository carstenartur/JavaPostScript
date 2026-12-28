// One Node process per backend and revision, with the same exports as browser/index.js.
import { readFile } from 'node:fs/promises';
import { createInterface } from 'node:readline';
import { pathToFileURL } from 'node:url';

const [engine, directory, ...sources] = process.argv.slice(2);
const url = file => pathToFileURL(directory + '/' + file);
async function load() {
  if (engine === 'js') return import(url('postscript.js'));
  await import(url('classes.wasm-runtime.js'));
  const bytes = await readFile(url('postscript.wasm'));
  return (await globalThis.TeaVM.wasmGC.load(bytes)).exports;
}
const api = await load();
const render = source => api.renderSvg(source, 100000, 0, 0, 480, 480, '', 0, '', false);
const reference = sources.map(render);
for (const svg of reference) console.log(Buffer.from(svg).toString('base64'));

const cpuTime = (process.threadCpuUsage ?? process.cpuUsage).bind(process);
for await (const line of createInterface({input: process.stdin})) {
  const results = new Array(Number(line) * sources.length);
  const start = cpuTime();
  const wall = process.hrtime.bigint();
  for (let i = 0; i < results.length; i++) results[i] = render(sources[i % sources.length]);
  const elapsed = process.hrtime.bigint() - wall;
  const cpu = cpuTime(start);
  for (let i = 0; i < results.length; i++) {
    if (results[i] !== reference[i % sources.length]) throw new Error('Inconsistent SVG at ' + i);
  }
  console.log((cpu.user + cpu.system) * 1000, String(elapsed), 0);
}
