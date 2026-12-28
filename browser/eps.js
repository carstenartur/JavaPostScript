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
