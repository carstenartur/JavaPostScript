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
  ['/progressive-fixture.ps', 'text/plain'],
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
    const progressive = await (await fetch('/progressive-fixture.ps')).text();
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
    const hole = '0 0 20 20 rectclip newpath 0 0 moveto 20 0 lineto 20 20 lineto 0 20 lineto closepath 5 5 moveto 15 5 lineto 15 15 lineto 5 15 lineto closepath eoclip clippath initclip 1 0 0 setrgbcolor fill';
    const stroke = '2 setlinewidth 2 5 moveto 18 5 lineto strokepath 1 0 0 setrgbcolor fill';
    const grid = '<< /ShadingType 1 /ColorSpace /DeviceGray /Domain [0 1 0 1] /Matrix [20 0 0 20 0 0] /Function << /FunctionType 0 /Domain [0 1 0 1] /Range [0 1] /Size [2 2] /BitsPerSample 8 /DataSource <004080FF> >> >> shfill';
    const mesh = '<< /ShadingType 4 /ColorSpace /DeviceRGB /DataSource [0 0 0 1 0 0 0 20 0 0 1 0 0 0 20 0 0 1] >> shfill';
    const calculator = '<< /ShadingType 1 /ColorSpace /DeviceGray /Domain [0 1 0 1] /Matrix [20 0 0 20 0 0] /Function << /FunctionType 4 /Domain [0 1 0 1] /Range [0 1] /Function {add .5 mul dup .5 gt {dup mul} if} >> >> shfill';
    const patternedStroke = '/p << /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 4 4] /XStep 4 /YStep 4 /PaintProc {pop 1 0 0 setrgbcolor 0 0 2 4 rectfill} >> matrix makepattern def /Pattern setcolorspace p setpattern 2 setlinewidth 0 5 moveto 20 5 lineto stroke';
    const cases = [progressive,hole,stroke,grid,mesh,calculator,patternedStroke];
    const actualCases = cases.map(s => wasm.renderSvg(s,options));
    const pp = await pixels(actualCases[0], [[10,10]]);
    const hp = await pixels(actualCases[1], [[1,1],[10,10]]);
    const sp = await pixels(actualCases[2], [[10,14],[10,7]]);
    const gp = await pixels(actualCases[3], [[1,18],[18,1]]);
    const mp = await pixels(actualCases[4], [[2,17],[17,2]]);
    const cp = await pixels(actualCases[5], [[1,18],[18,1]]);
    const tp = await pixels(actualCases[6], [[1,14],[3,14],[1,8]]);
    const newCases = actualCases.every((v,i)=>v===renderSvg(cases[i],options)) &&
      Math.abs(pp[0][0]-40)<=3 && Math.abs(pp[0][1]-160)<=3 && Math.abs(pp[0][2]-80)<=3 && pp[0][3]===255 &&
      hp[0][0]===255 && hp[0][3]===255 && hp[1][3]===0 &&
      sp[0][0]===255 && sp[0][3]===255 && sp[1][3]===0 &&
      gp[0][0]<30 && gp[1][0]>220 &&
      mp[0][0]>160 && mp[0][3]===255 && mp[1][3]===0 &&
      cp[0][0]<30 && cp[1][0]>200 &&
      tp[0][0]===255 && tp[0][3]===255 && tp[1][3]===0 && tp[2][3]===0;
    let blocked = false;
    try { wasm.renderSvg('{} loop', { ...options, budget: 100 }); } catch { blocked = true; }
    const binary = new Uint8Array([...new TextEncoder().encode('2 1 8 [2 0 0 -1 0 1] currentfile image\n'), 0, 255]);
    return { newCases, matches: w === js, top, bottom, worker: workerResult.id === 7 && workerResult.svg === w,
      blocked, shades: shadeSvg === renderSvg(shading, options) && shadePixels[0][0] < 60 && shadePixels[1][0] > 190,
      triangle: triangleSvg === renderSvg(triangle, options) && trianglePixels[0][3] > 0 && trianglePixels[1][3] === 0,
      jpeg: jpegSvg === renderSvg(jpeg, options) && jpegPixels[0][0] === 0 && jpegPixels[0][1] === 25 && jpegPixels[0][2] === 95 && jpegPixels[0][3] === 255,
      clip: clipPixels[0][0] === 255 && clipPixels[0][3] === 255 && clipPixels[1][3] === 0, binary: renderSvg(binary, options) === wasm.renderSvg(binary, options) };
  });
  assert.deepEqual(results, { newCases: true, matches: true, top: [255, 0, 0, 255], bottom: [0, 0, 255, 255], worker: true, blocked: true, shades: true, triangle: true, jpeg: true, clip: true, binary: true });
  assert.deepEqual(messages, []);
  console.log('Chromium ' + browser.version() + ': JS, Wasm GC, worker, binary currentfile, budget, TrueType, baseline/progressive JPEG, analytic, calculator and mesh shading, clip holes, strokepath, pattern strokes and canvas pixels passed.');
} finally {
  if (browser) await browser.close();
  await new Promise(resolve => server.close(resolve));
}
