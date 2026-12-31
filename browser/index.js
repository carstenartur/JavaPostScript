import * as javaScript from "./dist/postscript.js";
import {sourceText,fontPayload,colorTable,unpack,convert,loadWasm} from './eps.js';
export {createEpsConverter, standardLatinFonts} from './eps.js';
import { createRasterNavigator } from "./navigation.js";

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
  return [sourceText(source), budget, x, y, width, height, payload, ...colorTable(table), sampling === 'nearest'];
}
function invoke(engine, source, options) {
  const parameters = args(source, options);
  const level = options?.languageLevel;
  if (level !== undefined && ![1, 2, 3].includes(level)) throw new RangeError('Invalid PostScript language level');
  try {
    return level === undefined ? engine.renderSvg(...parameters) : engine.renderSvgAtLevel(...parameters, level);
  }
  catch (cause) {
    // Normalize runtime-specific wrapped Java exceptions without exposing implementation internals.
    throw new Error(cause?.message || String(cause) || 'PostScript execution failed', { cause });
  }
}
export function renderSvg(source, options) {
  return invoke(javaScript, source, options);
}
/** Inspect without executing PostScript. Byte views borrow the caller's buffer. */
export function inspectEps(source) {
  const input = unpack(source, javaScript);
  const [x,y,width,height] = javaScript.epsBounds(sourceText(input.postScript)).split(',').map(Number);
  return {...input,viewport:{x,y,width,height}};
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
  const engine = await loadWasm(wasmSource);
  return Object.freeze({
    openRasterDocument(source, options) { return open(engine.exports, source, options); },
    renderSvg(source, options) { return invoke(engine.exports, source, options); },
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
