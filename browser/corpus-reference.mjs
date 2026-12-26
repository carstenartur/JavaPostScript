import { readFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
import assert from 'node:assert/strict';

export async function compareCorpus(page) {
  const fixtures = [
    ['gnuplot-lines', .015, 'Helvetica', process.env.POSTSCRIPT_SANS],
    ['graphviz-graph', .025, 'Times-Roman', process.env.POSTSCRIPT_SERIF],
    ['inkscape-shapes', .010], ['matplotlib-lines', .010], ['dvips-typesetting', .020]
  ];
  const failures = [];
  for (const [file, limit, name, path] of fixtures) {
    const source = await readFile(new URL('../target/corpus/' + file + '.eps', import.meta.url));
    const [, x, y, right, top] = /^%%BoundingBox:\s+(-?\d+)\s+(-?\d+)\s+(-?\d+)\s+(-?\d+)/m.exec(source.toString('latin1')).map(Number);
    const options = { x, y, width: right - x, height: top - y };
    const reference = execFileSync('gs', ['-q', '-dSAFER', '-dBATCH', '-dNOPAUSE', '-dEPSCrop',
      '-r72', '-dGraphicsAlphaBits=4', '-dTextAlphaBits=4', '-sDEVICE=png16m',
      '-sOutputFile=-', '-'], { input: source, timeout: 30000 }).toString('base64');
    const font = name ? (await readFile(path)).toString('base64') : null;
    const values = await page.evaluate(async ({ source, options, reference, name, font, file }) => {
      const { renderSvg, createWasmRenderer } = await import('/index.js');
      const wasm = await createWasmRenderer();
      const decode = text => Uint8Array.from(atob(text), c => c.charCodeAt(0));
      if (font) options.fonts = { [name]: decode(font) };
      const canvas = document.createElement('canvas');
      const w = canvas.width = options.width, h = canvas.height = options.height;
      const ctx = canvas.getContext('2d', { willReadFrequently: true });
      async function pixels(url) {
        const image = new Image();
        image.src = url;
        await image.decode();
        if (url.startsWith('data:image/png') && (image.width !== w || image.height !== h)) throw Error('Incorrect raster dimensions');
        ctx.fillStyle = 'white';
        ctx.fillRect(0, 0, w, h);
        ctx.drawImage(image, 0, 0, w, h);
        return ctx.getImageData(0, 0, w, h).data;
      }
      const expected = await pixels('data:image/png;base64,' + reference);
      const results = [];
      for (const render of [renderSvg, wasm.renderSvg.bind(wasm)]) {
        const svg = render(decode(source), options);
        const url = URL.createObjectURL(new Blob([svg], { type: 'image/svg+xml' }));
        try {
          const actual = await pixels(url);
          if (!actual.some(v => v < 255)) throw Error('Blank canvas');
          if (file === 'matplotlib-lines') {
            for (const x of [98, 103, 107, 112, 116]) {
              const i = 4 * ((h - 8) * w + x);
              if (Math.abs(actual[i] - expected[i]) > 32) throw Error('PlotMarks mismatch at x=' + x);
            }
          }
          let sum = 0;
          for (let i = 0; i < actual.length; i++) sum += Math.abs(expected[i] - actual[i]);
          results.push(sum / (3 * w * h * 255));
        } finally { URL.revokeObjectURL(url); }
      }
      return results;
    }, { source: source.toString('base64'), options, name, font, file, reference });
    console.log(file, 'normalized RGB MAE (JS, Wasm)', values);
    if (!values.every(v => v <= limit)) failures.push(file);
  }
  assert.deepEqual(failures, []);
}
