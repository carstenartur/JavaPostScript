// Textareas normalize CRLF and CR to LF. Preserve the file bytes for currentfile
// and translate editor positions in both directions until the first edit.
export function documentSource(raw) {
  const starts = [0], extra = [];
  let length = 0;
  for (let i = 0; i < raw.length; i++) {
    length++;
    if (raw[i] === '\r' && raw[i+1] === '\n') {
      i++;
      extra.push(length);
    }
    if (raw[i] === '\r' || raw[i] === '\n') starts.push(length);
  }
  function count(array, pos, addIndex = false) {
    let lo = 0, hi = array.length;
    while (lo < hi) {
      const mid = (lo + hi) >>> 1;
      if (array[mid] + (addIndex ? mid + 1 : 0) <= pos) lo = mid + 1;
      else hi = mid;
    }
    return lo;
  }
  return {raw, viewport: bounds(raw), line: pos => count(starts, pos),
    column: pos => pos - starts[count(starts, pos) - 1] + 1,
    toSource: pos => pos + count(extra, pos),
    toEditor: pos => pos - count(extra, pos, true)};
}

function bounds(raw) {
  let depth = 0, best, hires;
  for (const line of raw.split(/\r\n?|\n/)) {
    if (line.startsWith('%%BeginDocument:')) depth++;
    if (line === '%%EndDocument' && depth) depth--;
    if (depth || !/^%%(HiRes)?BoundingBox:/.test(line)) continue;
    const values = line.slice(line.indexOf(':') + 1).trim().split(/\s+/).map(Number);
    if (values.length !== 4 || !values.every(Number.isFinite)) continue;
    const [x,y,right,top] = values, width = right-x, height = top-y;
    if (!(width > 0 && height > 0 && width <= 20000 && height <= 20000)) continue;
    const box = {x,y,width,height};
    if (line.startsWith('%%HiRes')) hires ??= box;
    else best ??= box;
  }
  return hires || best;
}

export async function readProgram(file) {
  if (!/\.(?:ps|eps|epsf)$/i.test(file.name)) throw new Error('Choose a .ps, .eps or .epsf file.');
  if (file.size > 16 * 1024 * 1024) throw new Error('File exceeds the 16 MiB container limit.');
  const input = new Uint8Array(await file.arrayBuffer());
  const {sections,isDos} = await import('./engine/debug/eps.js');
  const directory = isDos(input) ? (await import('./engine/debug/postscript.js')).epsDirectory : undefined;
  const {postScript:bytes,preview,offset} = sections(input,directory,262144);
  if (bytes.includes(0)) throw new Error('Binary PostScript content is unsupported.');
  let raw = '';
  for (let i=0; i<bytes.length; i+=8192) raw += String.fromCharCode(...bytes.subarray(i,i+8192));
  if (!raw.trim()) throw new Error('The selected file is empty.');
  if (offset && !raw.startsWith('%!PS-Adobe-')) throw new Error('Missing EPS program header.');
  return {raw,preview,offset};
}
