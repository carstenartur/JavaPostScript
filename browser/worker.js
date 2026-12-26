import { renderSvg, createWasmRenderer } from './index.js';
let wasm;
self.addEventListener('message', async ({ data }) => {
  const { id, source, options, engine = 'js' } = data ?? {};
  try {
    if (engine !== 'js' && engine !== 'wasm') throw new TypeError('Unknown renderer');
    const renderer = engine === 'wasm' ? await (wasm ??= createWasmRenderer()) : { renderSvg };
    self.postMessage({ id, svg: renderer.renderSvg(source, options) });
  } catch (error) {
    self.postMessage({ id, error: error?.message || String(error) });
  }
});
