// One circuit of the interpreter per worker. Restarting a worker also releases
// the VM, input and any partially computed raster when the user cancels.
import * as vm from './engine/debug/postscript.js';

import {fontPayload} from './engine/debug/eps.js';
import {outline} from './outline.js';

async function program(file) {
  if (!file.size || file.size > 10_000_000) throw new Error('Expected 1 to 10,000,000 bytes.');
  const bytes = new Uint8Array(await file.arrayBuffer());
  const chunks = [];
  // Preserve currentfile offsets and high bytes, including 0x80 through 0x9f.
  for (let i = 0; i < bytes.length; i += 8192)
    chunks.push(String.fromCharCode(...bytes.subarray(i, i + 8192)));
  return chunks.join('');
}

let width, height, source;

function scan(budget) {
  const report = [];
  let length = 0, update = 0;
  // Counts may be provisional until EOF. Publish a report only on success.
  const count = vm.analyzePages(source, budget, width, height, 72, row => {
    length += row.length;
    if (length > 8_000_000) throw new Error('Analysis report exceeds the browser limit.');
    report.push(JSON.parse(row));
    if (performance.now() > update) {
      self.postMessage({progress:report.length});
      update = performance.now() + 300;
    }
  });
  if (count !== report.length || count < 1) throw new Error('No complete output.');
  self.postMessage({report});
}

// Compare exact RGBA values. Desaturate unchanged pixels so even a page
// originally containing the marker color cannot produce false highlights.
function differences(pixels, base) {
  if (base.length !== pixels.length) throw new Error('Different page sizes.');
  let count = 0;
  for (let i=0; i<pixels.length; i+=4) {
    if (pixels[i] !== base[i] || pixels[i+1] !== base[i+1] ||
        pixels[i+2] !== base[i+2] || pixels[i+3] !== base[i+3]) {
      count++;
      pixels[i] = 241;
      pixels[i+1] = 0;
      pixels[i+2] = 110;
    } else {
      const gray = (pixels[i] + pixels[i+1] + pixels[i+2])/3;
      pixels[i] = pixels[i+1] = pixels[i+2] = 128 + gray/2;
    }
  }
  return count;
}

function preview({number, analyze, operation, base}) {
  if (!Number.isInteger(number) || number < 1 || number > 10000) throw new Error('Invalid page number.');
  if (vm.trySelectRasterPage(number) < 0) return self.postMessage({missing:number});
  const pixels = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y += 96) {
    const rows = Math.min(96, height - y);
    const bytes = operation == null ? vm.readRasterBand(width, height, y, rows) :
      vm.readOperationBand(operation, width, height, y, rows);
    if (bytes.length !== width * rows * 4) throw new Error('Incomplete raster band.');
    const offset = y * width * 4;
    for (let i = 0; i < bytes.length; i++) pixels[offset + i] = bytes.charCodeAt(i);
  }
  const changed = base ? differences(pixels,base) : undefined;
  const analysis = analyze ? JSON.parse(vm.selectedAnalysis()) : undefined;
  self.postMessage({number, width, height, pixels, analysis, changed}, [pixels.buffer]);
}

self.onmessage = async ({data}) => {
  try {
    if (data.file) {
      [width,height] = data.paper;
      source = await program(data.file);
      if (data.inspect) return self.postMessage({outline:outline(source)});
    }
    if (source != null) {
      if (data.font) {
        if (!data.font.size || data.font.size > 1_000_000) throw new Error('Choose a font up to 1 MB.');
        const bytes = new Uint8Array(await data.font.arrayBuffer());
        vm.setRasterFonts(fontPayload({[data.fontName]:bytes}));
      }
      if (data.scan) return scan(data.trusted ? 600_000_000 : 120_000_000);
      if (data.trusted) vm.openTrustedRasterJob(source, 600_000_000, width, height, 72);
      else vm.openRasterJob(source, 120_000_000, width, height, 72);
      source = undefined;
    }
    preview(data);
  } catch (error) {
    self.postMessage({error:error.message || 'The job could not be rendered.'});
  }
};
