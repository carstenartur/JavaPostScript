// Fixed viewport geometry is part of every comparison. Ignore boxes use
// [left,top,width,height] in preview pixels with a top-left origin.
import {previewPixels} from './preview-pixels.js';

export function masks(text,width,height) {
  if (!text.trim()) return [];
  const boxes = text.split(';').map(rect => rect.trim().split(/[ ,]+/).map(Number));
  if (boxes.length > 32 || boxes.some(box => {
    const [x,y,w,h] = box;
    return box.length !== 4 || !box.every(Number.isSafeInteger) ||
      x < 0 || y < 0 || w < 1 || h < 1 || x+w > width || y+h > height;
  })) throw new Error('Use up to 32 rectangles within the page, e.g. 10,20,80,40.');
  return boxes;
}

export function maskPixels(pixels,width,boxes) {
  for (const [x,y,w,h] of boxes) {
    for (let row=y; row<y+h; row++) {
      const start = (row*width+x)*4;
      pixels.fill(255,start,start+4*w);
    }
  }
  return pixels;
}

export function manifest(data,width,height,ignore) {
  if (data?.version !== 1 || !['afp','ps'].includes(data.format) ||
      data.width !== width || data.height !== height || data.dpi !== 72 ||
      JSON.stringify(data.ignore ?? []) !== JSON.stringify(ignore) ||
      !Array.isArray(data.sha256) || !data.sha256.length || data.sha256.length > 10000 ||
      !data.sha256.every(key => typeof key === 'string' && /^[a-f0-9]{64}$/.test(key)))
    throw new Error('Invalid comparison manifest or different paper, resolution or masks.');
  return data.sha256;
}

// Hash one complete RGBA page at a time. Never retain the full job in RAM.
// The extra selection executes the trailer and detects a late error.
export async function indexJob(vm,width,height,{ignore,left,right},progress) {
  if (!globalThis.crypto?.subtle) throw new Error('Use HTTPS or localhost for whole-job comparison.');
  const sha256 = [];
  let replays = 0;
  for (let n=1; ; n++) {
    if (n>1 && !vm.canAdvanceRasterJob() && ++replays > 128)
      throw new Error('Too many page replays. Use the JVM comparison for this job.');
    if (vm.trySelectRasterPage(n) < 0) break;
    if (n > 10000 || n*width*height > 2_000_000_000)
      throw new Error('Comparison page or pixel limit exceeded.');
    const {pixels} = previewPixels(vm,width,height,false);
    const digest = await crypto.subtle.digest('SHA-256',maskPixels(pixels,width,ignore));
    sha256.push(Array.from(new Uint8Array(digest),n=>n.toString(16).padStart(2,'0')).join(''));
    progress(n);
  }
  if (!sha256.length) throw new Error('Empty print job.');
  const index = {version:1,format:'ps',width,height,dpi:72,ignore,sha256};
  const pairs = left || right
    ? JSON.parse(vm.alignPrintPages((left ?? sha256).join(''),(right ?? sha256).join('')))
    : undefined;
  return {index,pairs};
}
