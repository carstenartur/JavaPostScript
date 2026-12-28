import * as javaScript from "./dist/postscript.js";
import { sections } from "./eps.js";
import { createRasterNavigator } from "./navigation.js";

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
function fontPayload(input) {
  const fonts = Object.entries(input ?? {});
  if (fonts.length > 16) throw new RangeError('Too many fonts');
  let total = 0;
  return fonts.map(([name, bytes]) => {
    if (!/^[A-Za-z0-9._+-]{1,128}$/.test(name) || !(bytes instanceof Uint8Array) || !bytes.length)
      throw new TypeError('Expected a font name and sfnt bytes');
    total += bytes.byteLength;
    if (total > 4_000_000) throw new RangeError('Font data exceeds limit');
    return name + ':' + bytes.length + ':' + sourceText(bytes);
  }).join('');
}
function args(source, options = {}) {
  const { x = 0, y = 0, width, height, budget = 1_000_000 } = options;
  if (![x, y, width, height].every(Number.isFinite) || width <= 0 || height <= 0 ||
      width > 20000 || height > 20000 || !Number.isSafeInteger(budget) || budget <= 0 || budget > 1_000_000) {
    throw new RangeError('Invalid viewport or execution budget');
  }
  const payload = fontPayload(options.fonts);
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
  return invoke(javaScript.renderSvg, source, options);
}
function asBytes(text) {
  const data = new Uint8Array(text.length);
  for (let i=0; i<data.length; i++) {
    const value = text.charCodeAt(i);
    if (value > 255) throw new TypeError('Expected Latin-1 text or bytes');
    data[i] = value;
  }
  return data;
}

function unpack(source, vm) {
  const bytes = typeof source === 'string' ? asBytes(sourceText(source)) : source;
  const result = sections(bytes, vm.epsDirectory);
  if (!result.postScript.length || result.postScript[0] !== 37 || result.postScript[1] !== 33)
    throw new Error('Expected EPS program header');
  return result;
}

/** Inspect without executing PostScript. Byte views borrow the caller's buffer. */
export function inspectEps(source) {
  const input = unpack(source, javaScript);
  const [x,y,width,height] = javaScript.epsBounds(sourceText(input.postScript)).split(',').map(Number);
  return {...input,viewport:{x,y,width,height}};
}

function convert(vm, source, budget, fonts) {
  if (!Number.isSafeInteger(budget) || budget < 1 || budget > 1_000_000)
    throw new RangeError('Invalid EPS execution budget');
  const {postScript} = unpack(source, vm);
  return asBytes(vm.renderEpsPdf(sourceText(postScript),budget,fonts == null ? '' : fontPayload(fonts)));
}

let conversionEngine;
export async function convertEpsToPdf(source, {engine='js',budget=1_000_000,fonts}={}) {
  if (engine === 'js') return convert(javaScript,source,budget,fonts);
  if (engine !== 'wasm') throw new TypeError('Unknown renderer');
  const renderer = await (conversionEngine ??= createWasmRenderer().catch(error => {
    conversionEngine = undefined;
    throw error;
  }));
  return renderer.convertEpsToPdf(source,{budget,fonts});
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
  return Object.freeze({
    openRasterDocument(source, options) { return open(engine.exports, source, options); },
    renderSvg(source, options) { return invoke(engine.exports.renderSvg, source, options); },
    convertEpsToPdf(source, {budget=1_000_000,fonts}={}) { return convert(engine.exports,source,budget,fonts); }
  });
}

const active = new WeakSet();
function open(vm, source, {columns, rows, dpi = 600, budget = 1_000_000, checkpointUnits = 0}) {
  if (active.has(vm)) throw new Error('Close the previous raster document first');
  if (![columns, rows, budget].every(Number.isSafeInteger) || !Number.isFinite(dpi) ||
      columns < 1 || rows < 1 || columns > 16384 || rows > 32768 || columns*rows > 100_000_000 ||
      dpi <= 0 || dpi > 9600 || budget < 1 || budget > 120_000_000)
    throw new RangeError('Invalid raster device or budget');
  const nav = createRasterNavigator(vm, checkpointUnits);
  vm.openRasterJob(sourceText(source), budget, columns, rows, dpi);
  active.add(vm);
  let live = true;
  function check() {
    if (!live) throw new Error('Closed raster document');
  }
  function close() {
    if (!live) return;
    live = false;
    active.delete(vm);
    nav.close();
  }
  return Object.freeze({
    select(page) {
      check();
      try { return ['start','resume','repeat','restore'][nav.select(page)]; }
      catch (error) { close(); throw error; }
    },
    readBand(top, count) {
      check();
      if (![top,count].every(Number.isSafeInteger) || top < 0 || count < 1 ||
          top+count > rows || count*columns > 4_000_000) throw new RangeError('Invalid band');
      const pixels = new Uint8Array(4*count*columns);
      const view = new DataView(pixels.buffer);
      let offset = 0;
      vm.copyRasterBand(columns, rows, top, count, (i,n,a,b,c,d,e,f,g,h) => {
        if (offset !== i || n !== Math.min(8,columns*count-i)) throw new Error('Invalid pixel block');
        if (n === 8) {
          view.setUint32(4*i,a,true); view.setUint32(4*i+4,b,true);
          view.setUint32(4*i+8,c,true); view.setUint32(4*i+12,d,true);
          view.setUint32(4*i+16,e,true); view.setUint32(4*i+20,f,true);
          view.setUint32(4*i+24,g,true); view.setUint32(4*i+28,h,true);
        } else {
          const words = [a,b,c,d,e,f,g,h];
          for (let j=0; j<n; j++) view.setUint32(4*(i+j),words[j],true);
        }
        offset += n;
      });
      if (offset !== count*columns) throw new Error('Incomplete band');
      return pixels;
    },
    dropCheckpoint() { check(); nav.drop(); },
    finish() { check(); try { return nav.finish(); } finally { close(); } },
    close
  });
}
export function openRasterDocument(source, options) {
  return open(javaScript, source, options);
}
