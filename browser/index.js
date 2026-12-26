import { renderSvg as javaScriptRender } from './dist/postscript.js';

function sourceText(source) {
  if (typeof source === 'string') {
    if (source.length > 1_000_000) throw new RangeError('PostScript input exceeds limit');
    return source;
  }
  if (!(source instanceof Uint8Array)) throw new TypeError('Expected string or Uint8Array');
  if (source.byteLength > 1_000_000) throw new RangeError('PostScript input exceeds limit');
  // Do not decode as UTF-8/Windows-1252: currentfile must preserve every byte.
  const chunks = [];
  for (let i = 0; i < source.length; i += 8192) chunks.push(String.fromCharCode(...source.subarray(i, i + 8192)));
  return chunks.join('');
}
function args(source, options = {}) {
  const { x = 0, y = 0, width, height, budget = 1_000_000 } = options;
  if (![x, y, width, height].every(Number.isFinite) || width <= 0 || height <= 0 ||
      width > 20000 || height > 20000 || !Number.isSafeInteger(budget) || budget <= 0 || budget > 1_000_000) {
    throw new RangeError('Invalid viewport or execution budget');
  }
  const fonts = Object.entries(options.fonts ?? {});
  if (fonts.length > 16) throw new RangeError('Too many fonts');
  let total = 0;
  const payload = fonts.map(([name, bytes]) => {
    if (!/^[A-Za-z0-9._+-]{1,128}$/.test(name) || !(bytes instanceof Uint8Array) || !bytes.length)
      throw new TypeError('Expected a font name and sfnt bytes');
    total += bytes.byteLength;
    if (total > 4_000_000) throw new RangeError('Font data exceeds limit');
    return name + ':' + bytes.length + ':' + sourceText(bytes);
  }).join('');
  const sampling = options.maskSampling === undefined ? 'honor' : options.maskSampling;
  if (sampling !== 'honor' && sampling !== 'nearest') throw new RangeError('Invalid mask sampling');
  const table = options.cmykTable;
  if (table !== undefined && (!Number.isInteger(table?.grid) || table.grid < 2 || table.grid > 21 ||
      !(table.rgb instanceof Uint8Array) || table.rgb.length !== 3 * table.grid ** 4))
    throw new RangeError('Invalid CMYK table');
  return [sourceText(source), budget, x, y, width, height, payload, table?.grid ?? 0, table ? sourceText(table.rgb) : '', sampling === 'nearest'];
}
function invoke(fn, source, options) {
  const parameters = args(source, options);
  try { return fn(...parameters); }
  catch (cause) {
    // Normalize runtime-specific wrapped Java exceptions without exposing implementation internals.
    throw new Error(cause?.message || String(cause) || 'PostScript execution failed', { cause });
  }
}
export function renderSvg(source, options) {
  return invoke(javaScriptRender, source, options);
}
/** The optional argument can be an already-fetched ArrayBuffer or typed-array view. */
export async function createWasmRenderer(wasmSource) {
  await import('./dist/classes.wasm-runtime.js');
  const url = new URL('./dist/postscript.wasm', import.meta.url);
  if (wasmSource === undefined) {
    if (typeof process !== 'undefined' && process.versions?.node && url.protocol === 'file:') {
      const { readFile } = await import('node:fs/promises');
      wasmSource = await readFile(url);
    } else wasmSource = url.href;
  }
  const engine = await globalThis.TeaVM.wasmGC.load(wasmSource);
  return Object.freeze({ renderSvg(source, options) { return invoke(engine.exports.renderSvg, source, options); } });
}
