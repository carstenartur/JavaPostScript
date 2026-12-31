// One circuit of the interpreter per worker. Restarting a worker also releases
// the VM, input and any partially computed raster when the user cancels.
import {load} from './debug-engine.js';
import {fontPayload} from './engine/debug/eps.js';
import {outline} from './outline.js';
import {jobNavigator} from './job-navigation.js';
import {previewPixels} from './preview-pixels.js';

async function program(file) {
  if (!file.size || file.size > 10_000_000) throw new Error('Expected 1 to 10,000,000 bytes.');
  const bytes = new Uint8Array(await file.arrayBuffer());
  const chunks = [];
  // Preserve currentfile offsets and high bytes, including 0x80 through 0x9f.
  for (let i = 0; i < bytes.length; i += 8192)
    chunks.push(String.fromCharCode(...bytes.subarray(i, i + 8192)));
  return chunks.join('');
}

let width, height, source, vm, navigate, runtime;

async function startEngine(data) {
  // Keep the original runtime for comparisons and cached previews even
  // if a subsequent worker has different access to the Wasm module.
  runtime = data.runtime ?? 'wasm';
  if (runtime === 'js') return load('js');
  try {
    return await load('wasm');
  } catch {
    if (data.runtime) throw new Error('Cannot reload WebAssembly. Reopen the job to choose a new engine.');
    runtime = 'js';
    return load('js');
  }
}

function scan(budget) {
  let batch = [], extra = 0, length = 0, update = 0;
  // Stream only the new rows. The final message confirms trailer success.
  const count = vm.reviewPages(source, budget, width, height, 72, (row,metadata) => {
    length += row.length;
    if (length > 8_000_000) throw new Error('Analysis report exceeds the browser limit.');
    extra += metadata.length;
    if (extra > 24_000_000) throw new Error('Review data exceeds the browser limit.');
    batch.push({...JSON.parse(row),...JSON.parse(metadata)});
    if (performance.now() >= update) {
      self.postMessage({batch});
      batch = [];
      update = performance.now() + 300;
    }
  });
  self.postMessage({batch,complete:count});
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

function preview({number, analyze, operation, base, lookBehind}) {
  const preceding = lookBehind ? previous => {
    // A non-renderable preceding page need not prevent a later preview.
    try { render({number:previous,analyze,prefetch:true}); } catch { /* Optional cache fill */ }
  } : null;
  if (!navigate(number,preceding)) return self.postMessage({missing:number});
  render({number,analyze,operation,base});
}

function render({number,analyze,operation,base,prefetch}) {
  const {pixels,analysis} = previewPixels(vm,width,height,analyze,operation);
  const changed = base ? differences(pixels,base) : undefined;
  self.postMessage({number, width, height, pixels, analysis, changed, prefetch, runtime}, [pixels.buffer]);
}

self.onmessage = async ({data}) => {
  try {
    if (data.file) {
      [width,height] = data.paper;
      source = await program(data.file);
      if (data.inspect) return self.postMessage({outline:outline(source)});
    }
    if (source != null) {
      // Choose once per job. Only startup can fall back. Replaying a failed
      // program would reset its budget and lose the cursor and pinned page.
      vm = await startEngine(data);
      if (data.font) {
        if (!data.font.size || data.font.size > 1_000_000) throw new Error('Choose a font up to 1 MB.');
        const bytes = new Uint8Array(await data.font.arrayBuffer());
        vm.setRasterFonts(fontPayload({[data.fontName]:bytes}));
      }
      if (data.scan) return scan(data.trusted ? 600_000_000 : 120_000_000);
      if (data.trusted) vm.openTrustedRasterJob(source, 600_000_000, width, height, 72);
      else vm.openRasterJob(source, 120_000_000, width, height, 72);
      if (data.indexJob) {
        source = undefined;
        const {indexJob} = await import('./compare-job-index.js');
        return self.postMessage(await indexJob(vm,width,height,data.indexJob,
          indexed => self.postMessage({indexed})));
      }
      navigate = jobNavigator(vm);
      source = undefined;
    }
    preview(data);
  } catch (error) {
    self.postMessage({error:error.message || 'The job could not be rendered.'});
  }
};
