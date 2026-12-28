// The same Java directory validator serves the CLI, browser and editor.
// Keep preview bytes outside the interpreter and preserve byte-based offsets.
export const maxEnvelope = 16 * 1024 * 1024;

export function isDos(bytes) {
  return bytes.length >= 4 && bytes[0] === 0xc5 && bytes[1] === 0xd0 &&
    bytes[2] === 0xd3 && bytes[3] === 0xc6;
}

export function sections(bytes, directory, maxSource = 1_000_000) {
  if (!(bytes instanceof Uint8Array)) throw new TypeError('Expected Uint8Array');
  if (bytes.length > maxEnvelope) throw new RangeError('EPS container exceeds 16 MiB');
  let offset = 0, length = bytes.length, preview;
  if (isDos(bytes)) {
    if (bytes.length < 30) throw new Error('Truncated DOS EPS header');
    let fields;
    try {
      fields = directory(String.fromCharCode(...bytes.subarray(0,30)), bytes.length);
    } catch (cause) {
      throw new Error('Invalid DOS EPS directory', {cause});
    }
    const [start,size,tiff,tiffSize,wmf,wmfSize] = fields.split(',').map(Number);
    offset = start;
    length = size;
    if (tiffSize) preview = {format:'tiff', bytes:bytes.subarray(tiff,tiff+tiffSize)};
    if (wmfSize) preview = {format:'wmf', bytes:bytes.subarray(wmf,wmf+wmfSize)};
  }
  if (length > maxSource) throw new RangeError('PostScript section exceeds ' + maxSource + ' bytes');
  return {offset,postScript:bytes.subarray(offset,offset+length),preview};
}

export function sourceText(source) {
  if (typeof source === 'string') {
    if (source.length > 1_000_000) throw new RangeError('PostScript input exceeds limit');
    return source;
  }
  if (!(source instanceof Uint8Array)) throw new TypeError('Expected string or Uint8Array');
  if (source.byteLength > 1_000_000) throw new RangeError('PostScript input exceeds limit');
  // Node can widen the exact view without allocating an array of argument words.
  if (typeof Buffer !== 'undefined' && typeof Buffer.from === 'function')
    return Buffer.from(source.buffer, source.byteOffset, source.byteLength).toString('latin1');
  // Do not decode as UTF-8/Windows-1252: currentfile must preserve every byte.
  const chunks = [];
  for (let i = 0; i < source.length; i += 8192) chunks.push(String.fromCharCode(...source.subarray(i, i + 8192)));
  return chunks.join('');
}
export function fontPayload(input) {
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

export function colorTable(table) {
  if (table !== undefined && (!Number.isInteger(table?.grid) || table.grid < 2 || table.grid > 21 ||
      !(table.rgb instanceof Uint8Array) || table.rgb.length !== 3 * table.grid ** 4))
    throw new RangeError('Invalid CMYK table');
  return [table?.grid ?? 0, table ? sourceText(table.rgb) : ''];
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

export function unpack(source, vm) {
  const bytes = typeof source === 'string' ? asBytes(sourceText(source)) : source;
  const result = sections(bytes, vm.epsDirectory);
  if (!result.postScript.length || result.postScript[0] !== 37 || result.postScript[1] !== 33)
    throw new Error('Expected EPS program header');
  return result;
}

export function convert(vm, source, budget, fonts) {
  if (!Number.isSafeInteger(budget) || budget < 1 || budget > 1_000_000)
    throw new RangeError('Invalid EPS execution budget');
  const {postScript} = unpack(source, vm);
  return asBytes(vm.renderEpsPdf(sourceText(postScript),budget,fonts == null ? '' : fontPayload(fonts)));
}

export async function loadWasm(wasmSource) {
  await import('./dist/classes.wasm-runtime.js');
  const url = new URL('./dist/postscript.wasm', import.meta.url);
  if (wasmSource === undefined) {
    if (typeof process !== 'undefined' && process.versions?.node && url.protocol === 'file:') {
      const { readFile } = await import('node:fs/promises');
      wasmSource = await readFile(url);
    } else wasmSource = url.href;
  }
  const engine = await globalThis.TeaVM.wasmGC.load(wasmSource);
  return engine;
}

/** One isolated VM and immutable color configuration for a stream of independent jobs. */
export async function createEpsConverter({wasmSource,cmykTable}={}) {
  const colors = colorTable(cmykTable);
  const {exports:vm} = await loadWasm(wasmSource);
  if (colors[0]) vm.configureEpsColors(...colors);
  return (source,{budget=1_000_000,fonts}={}) => convert(vm,source,budget,fonts);
}

// Map only faces the host supplied. Do not consult a filesystem, download
// anything or synthesize missing styles. Values are borrowed until rendering.
export function standardLatinFonts(files) {
  const fonts = {};
  const families = {
    NimbusSans: ['Helvetica','Helvetica-Bold','Helvetica-Oblique','Helvetica-BoldOblique'],
    NimbusRoman: ['Times-Roman','Times-Bold','Times-Italic','Times-BoldItalic'],
    NimbusMonoPS: ['Courier','Courier-Bold','Courier-Oblique','Courier-BoldOblique']
  };
  const styles = ['Regular','Bold','Italic','BoldItalic'];
  for (const [file,bytes] of Object.entries(files)) {
    const match = /^(NimbusSans|NimbusRoman|NimbusMonoPS)-(Regular|Bold|Italic|BoldItalic)\.otf$/.exec(file);
    if (!match || !(bytes instanceof Uint8Array) || bytes.length === 0)
      throw new TypeError('Expected URW Base 35 Latin OTF filename and bytes');
    fonts[families[match[1]][styles.indexOf(match[2])]] = bytes;
  }
  return fonts;
}
