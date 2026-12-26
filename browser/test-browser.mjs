import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { once } from 'node:events';

const { chromium } = createRequire(import.meta.url)('playwright');
const product = new Map([
  ['/index.js', 'text/javascript'],
  ['/triangle-fixture.ps', 'text/plain'],
  ['/jpeg-fixture.ps', 'text/plain'],
  ['/worker.js', 'text/javascript'],
  ['/dist/postscript.js', 'text/javascript'],
  ['/dist/classes.wasm-runtime.js', 'text/javascript'],
  ['/dist/postscript.wasm', 'application/wasm']
]);
const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://localhost').pathname;
  if (path === '/') {
    res.writeHead(200, { 'Content-Type': 'text/html' });
    return res.end('<!doctype html><meta charset="utf-8"><title>JavaPostScript browser test</title>');
  }
  if (!product.has(path)) { res.writeHead(404); return res.end(); }
  try {
    const bytes = await readFile(new URL('.' + path, import.meta.url));
    res.writeHead(200, { 'Content-Type': product.get(path) }); res.end(bytes);
  } catch { res.writeHead(500); res.end(); }
});
server.listen(0, '127.0.0.1');
await once(server, 'listening');
let browser;
try {
  const executablePath = process.env.CHROMIUM_EXECUTABLE || undefined;
  browser = await chromium.launch({ executablePath, headless: true, args: ['--no-sandbox', '--disable-gpu'] });
  const page = await browser.newPage();
  const messages = [];
  page.on('pageerror', error => messages.push(error.message));
  await page.goto('http://127.0.0.1:' + server.address().port);
  const results = await page.evaluate(async () => {
    const { renderSvg, createWasmRenderer } = await import('/index.js');
    const wasm = await createWasmRenderer();
    const options = { width: 20, height: 20, budget: 20000 };
    const source = '1 0 0 setrgbcolor 0 0 20 20 rectfill 0 0 1 setrgbcolor 0 0 10 10 rectfill';
    const js = renderSvg(source, options), w = wasm.renderSvg(source, options);
    const image = new Image();
    image.src = URL.createObjectURL(new Blob([w], { type: 'image/svg+xml' }));
    await image.decode();
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 20;
    const context = canvas.getContext('2d');
    context.drawImage(image, 0, 0, 20, 20);
    const top = [...context.getImageData(5, 5, 1, 1).data];
    const bottom = [...context.getImageData(5, 15, 1, 1).data];
    URL.revokeObjectURL(image.src);
    const workerResult = await new Promise((resolve, reject) => {
      const worker = new Worker('/worker.js', { type: 'module' });
      const timeout = setTimeout(() => { worker.terminate(); reject(Error('worker timeout')); }, 10000);
      worker.onmessage = ({ data }) => { clearTimeout(timeout); worker.terminate(); resolve(data); };
      worker.onerror = event => { clearTimeout(timeout); worker.terminate(); reject(Error(event.message)); };
      worker.postMessage({ id: 7, source, options, engine: 'wasm' });
    });
    const triangle = await (await fetch('/triangle-fixture.ps')).text();
    const jpeg = await (await fetch('/jpeg-fixture.ps')).text();
    const shading = '<< /ShadingType 2 /ColorSpace /DeviceGray /BBox [0 0 20 20] /Coords [0 0 20 0] /Function << /FunctionType 2 /Domain [0 1] /N 1 >> >> shfill';
    const clipped = '0 0 15 15 rectclip 5 5 15 15 rectclip clippath 1 0 0 setrgbcolor fill';
    async function pixels(svg, samples) {
      const im = new Image();
      im.src = URL.createObjectURL(new Blob([svg], { type: 'image/svg+xml' }));
      try {
        await im.decode(); context.clearRect(0, 0, 20, 20); context.drawImage(im, 0, 0, 20, 20);
        return samples.map(([x, y]) => [...context.getImageData(x,y,1,1).data]);
      } finally { URL.revokeObjectURL(im.src); }
    }
    const shadeSvg = wasm.renderSvg(shading, options), triangleSvg = wasm.renderSvg(triangle, options);
    const shadePixels = await pixels(shadeSvg, [[2,10],[17,10]]);
    const trianglePixels = await pixels(triangleSvg, [[3,16],[15,5]]);
    const clipPixels = await pixels(wasm.renderSvg(clipped, options), [[8,8],[2,2]]);
    const jpegSvg = wasm.renderSvg(jpeg, options), jpegPixels = await pixels(jpegSvg, [[3,15]]);
    let blocked = false;
    try { wasm.renderSvg('{} loop', { ...options, budget: 100 }); } catch { blocked = true; }
    const binary = new Uint8Array([...new TextEncoder().encode('2 1 8 [2 0 0 -1 0 1] currentfile image\n'), 0, 255]);
    return { matches: w === js, top, bottom, worker: workerResult.id === 7 && workerResult.svg === w,
      blocked, shades: shadeSvg === renderSvg(shading, options) && shadePixels[0][0] < 60 && shadePixels[1][0] > 190,
      triangle: triangleSvg === renderSvg(triangle, options) && trianglePixels[0][3] > 0 && trianglePixels[1][3] === 0,
      jpeg: jpegSvg === renderSvg(jpeg, options) && jpegPixels[0][0] === 0 && jpegPixels[0][1] === 25 && jpegPixels[0][2] === 95 && jpegPixels[0][3] === 255,
      clip: clipPixels[0][0] === 255 && clipPixels[0][3] === 255 && clipPixels[1][3] === 0, binary: renderSvg(binary, options) === wasm.renderSvg(binary, options) };
  });
  assert.deepEqual(results, { matches: true, top: [255, 0, 0, 255], bottom: [0, 0, 255, 255], worker: true, blocked: true, shades: true, triangle: true, jpeg: true, clip: true, binary: true });
  assert.deepEqual(messages, []);
  console.log('Chromium ' + browser.version() + ': JS, Wasm GC, worker, binary currentfile, budget, TrueType, baseline JPEG, analytic shading, convex clip and canvas pixels passed.');
} finally {
  if (browser) await browser.close();
  await new Promise(resolve => server.close(resolve));
}
