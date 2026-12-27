// Only the bounded PostScript interpreter sees source entered by a visitor.
let renderer;
async function load(engine) {
  if (engine === 'js') return (await import('./engine/debug/postscript.js')).inspectSvg;
  await import('./engine/debug/classes.wasm-runtime.js');
  const wasm = await globalThis.TeaVM.wasmGC.load(new URL('./engine/debug/postscript.wasm', import.meta.url).href);
  return wasm.exports.inspectSvg;
}

function unpack(result) {
  let start = 0;
  function line() {
    const end = result.indexOf('\n', start);
    if (end < 0) throw new Error('Incomplete debugger response.');
    const text = result.slice(start, end);
    start = end + 1;
    return text;
  }
  const [step, offset, next, count, dicts, depth, remaining, width, matrix, color, failure] =
    Array.from({length: 11}, line);
  const stack = line().split('\t').slice(0, -1), hit = line() === '1';
  const calls = Array.from({length: +depth}, () => {
    const [at, index, length, name] = line().split('\t');
    return {at: +at, index, length, name};
  });
  const scopes = [];
  for (let i = 0; i < +dicts; i++) {
    const [name, ...entries] = line().split('\t');
    scopes.push(name.startsWith('@') ? scopes[Number(name.slice(1))] : {name, entries});
  }
  return {svg: result.slice(start), step: +step, offset: +offset, next, count, dicts, depth,
    remaining, width, matrix, color, failure, stack, hit, calls, scopes};
}

self.onmessage = async ({data}) => {
  try {
    const debug = await (renderer ??= load(data.engine));
    const {x,y,width,height} = data.options;
    const result = debug(data.source, data.step, data.resume, data.stops.join(','), x,y,width,height);
    self.postMessage(unpack(result));
  } catch (error) {
    self.postMessage({error: error.message || 'Debug execution failed.'});
  }
};
