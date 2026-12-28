export async function load(engine) {
  if (engine === 'js') return import('./engine/debug/postscript.js');
  await import('./engine/debug/classes.wasm-runtime.js');
  const wasm = await globalThis.TeaVM.wasmGC.load(new URL('./engine/debug/postscript.wasm', import.meta.url).href);
  return wasm.exports;
}
