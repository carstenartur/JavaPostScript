import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { pathToFileURL } from 'node:url';
import { resolve, sep } from 'node:path';
import { once } from 'node:events';

const { chromium } = createRequire(import.meta.url)('playwright');
const packageUrl = process.env.POSTSCRIPT_TEST_PACKAGE
  ? pathToFileURL(resolve(process.env.POSTSCRIPT_TEST_PACKAGE) + sep)
  : import.meta.url;
const product = new Map([
  ['/index.js', 'text/javascript'],
  ['/eps.js', 'text/javascript'],
  ['/navigation.js', 'text/javascript'],
  ['/triangle-fixture.ps', 'text/plain'],
  ['/jpeg-fixture.ps', 'text/plain'],
  ['/progressive-fixture.ps', 'text/plain'],
  ['/cff-fixture.ps', 'text/plain'],
  ['/ttc-fixture.ps', 'text/plain'],
  ['/vertical-fixture.ps', 'text/plain'],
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
    const bytes = await readFile(new URL('.' + path, path.endsWith('.ps') ? import.meta.url : packageUrl));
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
  const instance = process.env.POSTSCRIPT_TEST_INSTANCE ? await readFile(process.env.POSTSCRIPT_TEST_INSTANCE, 'utf8') : null;
  const results = await page.evaluate(async (instance) => {
    const { convertEpsToPdf, inspectEps, renderSvg, createWasmRenderer, openRasterDocument } = await import('/index.js');
    const wasm = await createWasmRenderer();
    const eps = '%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: -5 0 15 10\n-5 0 20 10 rectfill';
    if (inspectEps(eps).viewport.width !== 20) throw Error('EPS bounds');
    const workerPdf = await new Promise((resolve,reject) => {
      const worker = new Worker('/worker.js',{type:'module'});
      const timer = setTimeout(()=>{worker.terminate();reject(Error('EPS timeout'));},15000);
      worker.onmessage = ({data}) => {
        worker.terminate();
        clearTimeout(timer);
        if (data.error) reject(Error(data.error)); else resolve(data.pdf);
      };
      worker.onerror = e => {worker.terminate();clearTimeout(timer);reject(Error(e.message));};
      worker.postMessage({id:9,operation:'epsToPdf',source:eps,engine:'wasm'});
    });
    for (const pdf of [await convertEpsToPdf(eps),workerPdf]) {
      if (!(pdf instanceof Uint8Array) || new TextDecoder().decode(pdf.slice(0,5)) !== '%PDF-')
        throw Error('Browser EPS to PDF');
    }
    for (const open of [openRasterDocument, wasm.openRasterDocument]) {
      const job = open('showpage 0 0 20 20 rectfill showpage 1 0 0 setrgbcolor showpage',
        {columns:101, rows:101, checkpointUnits:4000000});
      if (job.select(2)!=='start' || job.readBand(98,3)[0]!==0 ||
          job.select(1)!=='start' || job.readBand(98,3)[0]!==255 ||
          job.select(2)!=='restore' || job.readBand(98,3)[0]!==0 ||
          job.select(3)!=='resume' || !job.finish()) throw Error('Raster navigation');
    }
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
    // Each synthetic program leaves one boolean. Check the resulting ink and
    // blank region independently so identical errors in both engines fail too.
    const probes = {
      radix: '16#FFFFFFFF -1 eq (16#80000000) cvi -2147483648 eq and',
      overflow: '(16#100000000) {token} stopped exch pop $error /errorname get /limitcheck eq and',
      realOverflow: '(1e999) {cvr} stopped exch pop $error /errorname get /limitcheck eq and',
      syntax: '(<~!~>) {token} stopped exch pop $error /errorname get /syntaxerror eq and',
      bounds: 'gsave [1 0 1 1 0 0] concat 0 0 moveto 3 8 lineto pathbbox ' +
        '8 eq exch 11 eq and exch 0 eq and exch -8 eq and grestore',
      pathLimit: 'gsave 0 0 10 10 setbbox 2 2 moveto {3 4 11 1 2 3 curveto} stopped ' +
        '{clear $error /errorname get /rangecheck eq} {false} ifelse grestore',
      userPath: 'gsave .25 .75 translate {0 0 10 10 setbbox 1 2 moveto 3 4 lineto} uappend ' +
        'currentpoint 4.25 eq exch 2.75 eq and grestore',
      standardHandler: '{pop} stopped $error /errorname get /stackunderflow eq and ' +
        '$error /ostack get length 0 eq and errordict /handleerror get exec $error /newerror get not and',
      realControl: '1 .5 1 {type /realtype eq} for',
      implicitResource: '7 /ShadingType findresource 7 eq /ASCII85Encode /Filter resourcestatus ' +
        '{pop pop true} {false} ifelse and',
      enumeration: '(Null*) {dup type /stringtype eq exch (NullEncode) eq and} 32 string /Filter resourceforall',
      baseFontMapping: '/BF << /FontType 3 /FontMatrix [1 0 0 1 0 0] /FontBBox [0 0 1 1] ' +
        '/Encoding 256 array /BuildGlyph {exch pop /A eq {2} {3} ifelse 0 setcharwidth} >> definefont pop ' +
        '/CIDInit /ProcSet findresource begin 12 dict begin begincmap ' +
        '1 begincodespacerange <00> <ff> endcodespacerange 1 beginbfchar <01> /A endbfchar ' +
        '1 beginbfrange <02> <03> [/B /A] endbfrange endcmap /Local currentdict /CMap defineresource pop end end ' +
        '/Comp /Local [/BF] composefont 2 scalefont setfont <010203> stringwidth 0 eq exch 14 eq and',
      renderingIntent: '<< /PageDeviceName /Proof >> setpagedevice ' +
        '/X.Proof.none << /ColorRenderingType 1 >> /ColorRendering defineresource pop ' +
        '/X findcolorrendering exch /X.Proof.none eq and',
      procedureSource: '{(41>)} /ASCIIHexDecode filter read exch 65 eq and',
      ascii85: '/s 7 string def s /ASCII85Encode filter dup (ABCD) writestring closefile s (5sdq,~>) eq',
      runLength: '/s 5 string def s 3 /RunLengthEncode filter dup (AAAAAA) writestring closefile s <FE41FE4180> eq',
      chained: '/s 5 string def s /ASCIIHexEncode filter << /CloseTarget true >> /NullEncode filter ' +
        'dup (AB) writestring closefile s (4142>) eq'
    };
    for (const [label, probe] of Object.entries(probes)) {
      for (const [engine, render] of [['JS', renderSvg], ['Wasm', wasm.renderSvg]]) {
        const svg = render(probe + ' {0 0 10 10 rectfill} if', options);
        const [inside, outside] = await pixels(svg, [[5,15], [15,5]]);
        if (inside[3] !== 255 || outside[3] !== 0) throw Error(engine + ' failed ' + label);
      }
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
    const cff = await (await fetch('/cff-fixture.ps')).text();
    const ttc = await (await fetch('/ttc-fixture.ps')).text();
    const boundary = '0 0 0 7 0 13 0 20 7 20 13 20 20 20 20 13 20 7 20 0 13 0 7 0 ';
    const coons = '<< /ShadingType 6 /ColorSpace /DeviceGray /DataSource [0 '+boundary+'0 .25 1 .75] >> shfill';
    const tensor = '<< /ShadingType 7 /ColorSpace /DeviceGray /DataSource [0 '+boundary+'7 7 7 13 13 13 13 7 0 .25 1 .75] >> shfill';
    const cmyk = '<< /ShadingType 2 /ColorSpace /DeviceCMYK /Coords [0 0 20 0] /Function << /FunctionType 2 /Domain [0 1] /C0 [0 0 0 0] /C1 [1 0 0 0] /N 1 >> >> shfill';
    const hairline = '0 setlinewidth 2 5 moveto 18 5 lineto 1 0 0 setrgbcolor stroke';
    const orient = '<< /PageSize [20 20] /Orientation 1 >> setpagedevice 1 0 0 setrgbcolor 0 0 5 5 rectfill';
    const type3 = '/enc 256 array def 0 1 255 {enc exch /A put} for /F << /FontType 3 /FontName /F /FontMatrix [1 0 0 1 0 0] /FontBBox [0 0 2 4] /Encoding enc /BuildGlyph {pop pop 3 0 setcharwidth 0 0 2 4 rectfill} >> definefont pop ';
    const composite = type => type3+'/Comp << /FontType 0 /FontMatrix [1 0 0 1 0 0] /FMapType '+type+' /Encoding [0 1] /FDepVector [/F findfont /F findfont 2 scalefont] >> definefont setfont 1 2 moveto '+(type===3?'<41FF0141FF0041>':'<410E410F41>')+' show';
    const userPath = '/p {0 0 20 20 setbbox 0 0 moveto 10 0 lineto 10 10 lineto 0 10 lineto closepath} def /g gstate def {1 exch sub} settransfer 0 setgray /p load ufill g setgstate 1 0 0 setrgbcolor 10 0 10 10 rectfill';
    // CIDFont uses the same original synthetic TrueType fixture as the Type42 test.
    const cid = triangle.substring(0,triangle.indexOf('definefont')+'definefont'.length)+' pop /CID << /CIDFontType 2 /CIDCount 2 /CIDMap <0001> /GDBytes 1 /FontMatrix [1 0 0 1 0 0] /sfnts /Triangle findfont /sfnts get >> /CIDFont defineresource pop /Comp /Identity-H [/CID] composefont 10 scalefont setfont 2 2 moveto <0001> show';
    const segmented = cid.replace('/CIDMap <0001> /GDBytes 1', '/CIDMap [<000000> <01>] /GDBytes 2');
    for (const render of [renderSvg, wasm.renderSvg]) {
      if (render(segmented, options) !== render(cid, options)) throw Error('segmented CIDMap mismatch');
    }
    const vertical = (await (await fetch('/vertical-fixture.ps')).text())+' 10 18 moveto <00010001> show';
    const spot = '[/Separation /Spot /DeviceRGB {1 exch sub 0 0}] setcolorspace .25 setcolor 0 0 10 10 rectfill';
    const binaryTokens = new Uint8Array([0x88,0,0x88,0,0x88,10,0x88,10,...new TextEncoder().encode(' rectfill')]);
    const indexedImage = '[/Indexed /DeviceRGB 1 <FF000000FF00>] setcolorspace << /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 1 /Decode [0 1] /ImageMatrix [.1 0 0 -.05 0 1] /DataSource <40> >> image';
    const streamFont = '/CIDInit /ProcSet findresource begin 12 dict begin /CIDFontName /C def /CIDFontType 0 def /CIDCount 1 def /FDBytes 0 def /GDBytes 1 def /FDArray [<< /Private << /lenIV -1 /SubrCount 1 /SubrMapOffset 2 /SDBytes 1 >> >>] def (Hex) 13 StartData\n0407070c8b0a0e8bf8880d0b F>\n/F /Identity-H [/C] composefont 10 scalefont setfont 0 0 <0000> stringwidth pop 10 rectfill';
    const executable = '(0 0 10 10 rectfill) cvx exec';
    const interpolated = indexedImage.replace('/ImageType 1','/ImageType 1 /Interpolate true');
    const verticalType1 = '/C0 << /CIDFontType 0 /CIDCount 1 /FDBytes 0 /GDBytes 1 /FDArray [<< /Private << /lenIV -1 >> >>] /GlyphData <020a8b8b8bfe7c0c070e> >> /CIDFont defineresource pop /F /Identity-V [/C0] composefont 10 scalefont setfont 0 0 10 <0000> stringwidth neg exch pop rectfill';
    const filtered = '(34313E>) << /Filter [/ASCIIHexDecode /ASCIIHexDecode] >> /ReusableStreamDecode filter read pop 65 eq <80> <7f> gt and {0 0 10 10 rectfill} if';
    const keyMask = indexedImage.replace('/ImageType 1','/ImageType 4 /MaskColor [1]');
    const duplex = '<< /Duplex true /Tumble true >> setpagedevice currentpagedevice dup /Duplex get exch /Tumble get and {0 0 10 10 rectfill} if';
    const cases = [progressive,hole,stroke,grid,mesh,calculator,patternedStroke,cff,ttc,coons,tensor,cmyk,hairline,orient,composite(3),composite(8),userPath,cid,vertical,spot,binaryTokens,indexedImage,streamFont,executable,interpolated,verticalType1,filtered,keyMask,duplex];
    if (instance) {
      const rendered = wasm.renderSvg(instance,options);
      const [edge, outside] = await pixels(rendered,[[15,9],[18,9]]);
      if (rendered !== renderSvg(instance,options) || !edge[3] || outside[3]) throw Error('Static variable instance mismatch');
    }
    const actualCases = cases.map(s => wasm.renderSvg(s,options));
    const pp = await pixels(actualCases[0], [[10,10]]);
    const hp = await pixels(actualCases[1], [[1,1],[10,10]]);
    const sp = await pixels(actualCases[2], [[10,14],[10,7]]);
    const gp = await pixels(actualCases[3], [[1,18],[18,1]]);
    const mp = await pixels(actualCases[4], [[2,17],[17,2]]);
    const cp = await pixels(actualCases[5], [[1,18],[18,1]]);
    const tp = await pixels(actualCases[6], [[1,14],[3,14],[1,8]]);
    const cffp = await pixels(actualCases[7], [[7,15],[17,2]]);
    const ttcp = await pixels(actualCases[8], [[7,15],[17,2]]);
    const coonp = await pixels(actualCases[9], [[1,18],[18,1]]);
    const tensorp = await pixels(actualCases[10], [[1,18],[18,1]]);
    const cmykp = await pixels(actualCases[11], [[1,10],[18,10]]);
    const hairp = await pixels(actualCases[12], [[10,14],[10,10]]);
    const orip = await pixels(actualCases[13], [[17,17],[2,2]]);
    const switchp = await pixels(actualCases[14], [[1,16],[5,11],[11,16],[17,11]]);
    const shiftp = await pixels(actualCases[15], [[1,16],[5,11],[11,16],[17,11]]);
    const userp = await pixels(actualCases[16], [[5,15],[15,15],[5,5]]);
    const cidp = await pixels(actualCases[17], [[4,15],[17,2]]);
    const vp = await pixels(actualCases[18], [[9,7],[9,17],[17,2]]);
    const spotp = await pixels(actualCases[19], [[5,15],[15,5]]);
    const btp = await pixels(actualCases[20], [[5,15],[15,5]]);
    const ip = await pixels(actualCases[21], [[5,10],[15,10]]);
    const fontBox = await pixels(actualCases[22], [[2,15],[7,15]]);
    const stringBox = await pixels(actualCases[23], [[5,15],[15,5]]);
    const smooth = await pixels(actualCases[24], [[10,10]]);
    const [verticalBox, filteredBox, maskBox, duplexBox] = await Promise.all(actualCases.slice(25).map(svg=>pixels(svg,[[5,15],[15,5]])));
    const extended = [verticalBox,filteredBox,maskBox,duplexBox].every(([inside,outside])=>inside[3]===255 && outside[3]===0) && fontBox[0][3]===255 && fontBox[1][3]===0 && stringBox[0][3]===255 && stringBox[1][3]===0 &&
      smooth[0][0]>0 && smooth[0][1]>0 && ip[0][0]===255 && ip[0][1]===0 && ip[1][0]===0 && ip[1][1]===255 && vp[0][3]>0 && vp[1][3]>0 && vp[2][3]===0 && Math.abs(spotp[0][0]-191)<=1 && spotp[0][1]===0 && spotp[0][3]===255 && spotp[1][3]===0 && btp[0][3]===255 && btp[1][3]===0;
    const newCases = extended && userp[0][0]===255 && userp[0][1]===255 && userp[0][3]===255 && userp[1][0]===255 && userp[1][1]===0 && userp[2][3]===0 && cidp[0][3]===255 && cidp[1][3]===0 && actualCases.every((v,i)=>v===renderSvg(cases[i],options)) &&
      Math.abs(pp[0][0]-40)<=3 && Math.abs(pp[0][1]-160)<=3 && Math.abs(pp[0][2]-80)<=3 && pp[0][3]===255 &&
      hp[0][0]===255 && hp[0][3]===255 && hp[1][3]===0 &&
      sp[0][0]===255 && sp[0][3]===255 && sp[1][3]===0 &&
      gp[0][0]<30 && gp[1][0]>220 &&
      mp[0][0]>160 && mp[0][3]===255 && mp[1][3]===0 &&
      cp[0][0]<30 && cp[1][0]>200 &&
      tp[0][0]===255 && tp[0][3]===255 && tp[1][3]===0 && tp[2][3]===0 &&
      cffp[0][3]===255 && cffp[1][3]===0 && ttcp[0][3]===255 && ttcp[1][3]===0 &&
      coonp[0][0]<30 && coonp[1][0]>220 && tensorp[0][0]<30 && tensorp[1][0]>220 &&
      cmykp[0][0]>220 && cmykp[1][0]<40 && cmykp[1][1]===255 &&
      hairp[0][3]>0 && hairp[1][3]===0 && orip[0][0]===255 && orip[0][3]===255 && orip[1][3]===0 && switchp[0][3]===255 && switchp[1][3]===255 && switchp[2][3]===255 && switchp[3][3]===0 && JSON.stringify(switchp)===JSON.stringify(shiftp);
    let blocked = false;
    try { wasm.renderSvg('{} loop', { ...options, budget: 100 }); } catch { blocked = true; }
    const binary = new Uint8Array([...new TextEncoder().encode('2 1 8 [2 0 0 -1 0 1] currentfile image\n'), 0, 255]);
    return { newCases, matches: w === js, top, bottom, worker: workerResult.id === 7 && workerResult.svg === w,
      blocked, shades: shadeSvg === renderSvg(shading, options) && shadePixels[0][0] < 60 && shadePixels[1][0] > 190,
      triangle: triangleSvg === renderSvg(triangle, options) && trianglePixels[0][3] > 0 && trianglePixels[1][3] === 0,
      jpeg: jpegSvg === renderSvg(jpeg, options) && jpegPixels[0][0] === 0 && jpegPixels[0][1] === 25 && jpegPixels[0][2] === 95 && jpegPixels[0][3] === 255,
      clip: clipPixels[0][0] === 255 && clipPixels[0][3] === 255 && clipPixels[1][3] === 0, binary: renderSvg(binary, options) === wasm.renderSvg(binary, options) };
  }, instance);
  assert.deepEqual(results, { newCases: true, matches: true, top: [255, 0, 0, 255], bottom: [0, 0, 255, 255], worker: true, blocked: true, shades: true, triangle: true, jpeg: true, clip: true, binary: true });
  if (process.env.POSTSCRIPT_GS_REFERENCE === "1") {
    const { compareReference } = await import("./ghostscript-reference.mjs");
    await compareReference(page);
  }
  if (process.env.POSTSCRIPT_EPS_CORPUS === "1") {
    const { compareCorpus } = await import("./corpus-reference.mjs");
    await compareCorpus(page);
  }
  assert.deepEqual(messages, []);
  console.log('Chromium ' + browser.version() + ': JS, Wasm GC, worker, binary currentfile, budget, TrueType, baseline/progressive JPEG, analytic, calculator and mesh shading, clip holes, strokepath, pattern strokes, CFF/TTC, Coons/tensor meshes, CMYK, hairlines, orientation, composite font shifts, user paths, transfer, graphics states, CID font composition, vertical CID, spot colors, binary tokens, Indexed image, streamed CID subroutines, executable strings, interpolation and canvas pixels passed.');
} finally {
  if (browser) await browser.close();
  await new Promise(resolve => server.close(resolve));
}
