// The debug build comes from this Git revision. No code entered by a visitor
// is evaluated as JavaScript. Only the bounded PostScript interpreter sees it.
let renderer;
async function load(engine) {
  if (engine === 'js') return (await import('./engine/debug/postscript.js')).debugSvg;
  await import('./engine/debug/classes.wasm-runtime.js');
  const wasm = await globalThis.TeaVM.wasmGC.load(new URL('./engine/debug/postscript.wasm', import.meta.url).href);
  return wasm.exports.debugSvg;
}

self.onmessage = async ({data}) => {
  try {
    const debug = await (renderer ??= load(data.engine));
    const result = debug(data.source, data.step, data.stop);
    const fields = result.split('\n', 13);
    const svg = result.slice(fields.join('\n').length + 1);
    const [step, offset, next, count, dicts, depth, remaining, width, matrix, color, failure, values, names] = fields;
    const items = text => text.split('\t').slice(0, -1);
    self.postMessage({svg, step: +step, offset: +offset, next, count, dicts, depth,
      remaining, width, matrix, color, failure, stack: items(values), bindings: items(names)});
  } catch (error) {
    self.postMessage({error: error.message || 'Debug execution failed.'});
  }
};
