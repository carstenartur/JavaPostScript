import assert from 'node:assert/strict';
import test from 'node:test';
import { inspectEps, convertEpsToPdf, renderSvg, createWasmRenderer, openRasterDocument } from './index.js';
const options = { width: 40, height: 40, budget: 100000 };
const wasm = await createWasmRenderer();
const examples = {
  vector: '1 0 0 setrgbcolor 0 0 10 10 rectfill 2 2 moveto 10 10 lineto stroke',
  clip: '0 0 20 20 rectclip 1 setgray 0 0 40 40 rectfill',
  type3: '/enc 256 array def enc 65 /A put /F << /FontType 3 /FontMatrix [.1 0 0 .1 0 0] /Encoding enc /BuildGlyph {pop pop 10 0 setcharwidth 0 0 8 8 rectfill} >> definefont setfont 2 2 moveto (AA) show',
  pattern: '/p << /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 4 4] /XStep 4 /YStep 4 /PaintProc {pop 1 0 0 setrgbcolor 0 0 2 4 rectfill} >> matrix makepattern def /Pattern setcolorspace p setpattern 0 0 8 8 rectfill',
  resource: '/red {1 0 0 setrgbcolor} /ProcSet defineresource pop /red /ProcSet findresource exec 0 0 10 10 rectfill',
  raster: '2 2 8 [2 0 0 -2 0 2] <FF000000FF000000FFFFFF00> false 3 colorimage',
  filter: '2 1 8 [2 0 0 -1 0 1] (00FF>) /ASCIIHexDecode filter image',
  binary: Uint8Array.from([...new TextEncoder().encode('2 1 8 [2 0 0 -1 0 1] currentfile image\n'), 0, 255])
};
for (const [name, source] of Object.entries(examples)) {
  test(name, () => {
    const js = renderSvg(source, options), w = wasm.renderSvg(source, options);
    assert.ok(js.startsWith('<svg'));
    assert.equal(w, js);
    assert.match(js, /<(path|image) /);
  });
}
test('errors and hard budget are enforced on both backends', () => {
  for (const fn of [renderSvg, wasm.renderSvg]) {
    assert.throws(() => fn('doesnotexist', options));
    assert.throws(() => fn('{} loop', { ...options, budget: 100 }));
    assert.throws(() => fn('(/etc/passwd) (r) file', options));
    assert.throws(() => fn('1 1 moveto', { width: 0, height: 10 }));
  }
});

test('font options reject invalid names and malformed programs on both backends', () => {
  for (const fn of [renderSvg, wasm.renderSvg]) {
    assert.throws(() => fn('showpage', { ...options, fonts: { 'a:b': new Uint8Array([0]) } }), TypeError);
    assert.throws(() => fn('showpage', { ...options, fonts: { Helvetica: new Uint8Array([0]) } }));
    assert.throws(() => fn('showpage', { ...options, fonts: { Helvetica: new Uint8Array(1000001) } }), RangeError);
  }
});

test('sampled CMYK tables are bounded and apply on both backends', () => {
  const ps = '0 0 0 1 setcmykcolor 0 0 10 10 rectfill';
  const rgb = new Uint8Array(48);
  rgb.set([255,0,0],3);
  for (const render of [renderSvg, wasm.renderSvg]) {
    assert.throws(() => render(ps,{...options,maskSampling:'invalid'}), RangeError);
    assert.equal(render(ps,{...options,cmykTable:{grid:2,rgb}}),
      render('1 0 0 setrgbcolor 0 0 10 10 rectfill',options));
    for (const table of [null, {grid:3,rgb}, {grid:22,rgb}, {grid:2,rgb:[1,2]}])
      assert.throws(() => render(ps,{...options,cmykTable:table}),RangeError);
  }
});

test('binary Type 1 input resumes the original stream', () => {
  const block = Buffer.from('d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9', 'hex');
  const ps = Buffer.concat([Buffer.from('currentfile eexec '), block, Buffer.from('\nx 42 eq {2 3 4 5 rectfill} if')]);
  for (const render of [renderSvg, wasm.renderSvg.bind(wasm)])
    assert.equal(render(ps, options), render('2 3 4 5 rectfill', options));
});

for (const [kind,open] of [['js',openRasterDocument],['wasm',wasm.openRasterDocument]]) {
  test(kind+' bounded backward seek, restoration and cleanup', () => {
    const source='/a [1] def 1 0 0 setrgbcolor 0 0 20 20 rectfill showpage '+
      'a 0 7 put 0 0 1 setrgbcolor 0 0 20 20 rectfill showpage '+
      'a 0 get 7 ne {unexpected} if 0 1 0 setrgbcolor 0 0 20 20 rectfill showpage';
    const opts={columns:101,rows:101,checkpointUnits:4000000};
    const job=open(source,opts);
    assert.throws(()=>open(source,opts));
    assert.equal(job.select(2),'start');
    const page=job.readBand(98,3);
    assert.deepEqual([...page.slice(-4)],[0,0,255,255]);
    assert.equal(job.select(1),'start');
    assert.equal(job.select(2),'restore');
    assert.deepEqual(job.readBand(98,3),page);
    assert.equal(job.select(2),'repeat');
    assert.equal(job.select(3),'resume');
    assert.equal(job.finish(),true);
    assert.throws(()=>job.select(1));
    for (const units of [0,1,4000000]) {
      const next=open(source,{...opts,checkpointUnits:units});
      next.select(2); next.select(1);
      if (units===4000000) next.dropCheckpoint();
      assert.equal(next.select(3),'resume');
      next.close(); next.close();
    }
    const last=open(source,opts);
    last.select(2); last.select(1);
    assert.equal(last.select(3),'restore');
    assert.equal(last.finish(),true);
    assert.throws(()=>open(source,opts).select(4));
    open(source,opts).close();
  });
}

const eps = '%!PS-Adobe-3.0 EPSF-3.0\r\n%%BoundingBox: (atend)\r\n%%EndComments\r\n' +
  '12 -8 16 24 rectfill showpage\r\n%%Trailer\r\n%%BoundingBox: 12 -8 28 16\r\n%%EOF\n';
test('EPS envelope preserves byte offsets, ignores executable-looking preview bytes', async () => {
  const postScript = Buffer.from(eps);
  const preview = Buffer.from('not_a_real_operator');
  const header = Buffer.alloc(30);
  header.writeUInt32BE(0xc5d0d3c6);
  header.writeUInt32LE(30,4);
  header.writeUInt32LE(postScript.length,8);
  header.writeUInt32LE(30+postScript.length,12);
  header.writeUInt32LE(preview.length,16);
  header.writeUInt16LE(0xffff,28);
  const source = Buffer.concat([header,postScript,preview]);
  const info = inspectEps(source);
  assert.deepEqual(info.viewport,{x:12,y:-8,width:16,height:24});
  assert.equal(info.offset,30);
  assert.equal(info.preview.format,'wmf');
  assert.equal(Buffer.compare(info.preview.bytes,preview),0);
  assert.equal(Buffer.compare(info.postScript,postScript),0);
  for (const engine of ['js','wasm']) {
    const pdf = await convertEpsToPdf(source,{engine});
    assert.ok(pdf instanceof Uint8Array);
    const text = Buffer.from(pdf).toString('latin1');
    assert.match(text,/^%PDF-/);
    assert.match(text,/%%EOF\s*$/);
    assert.doesNotMatch(text,/not_a_real_operator/);
    await assert.rejects(convertEpsToPdf(source.subarray(0,-1),{engine}));
    await assert.rejects(convertEpsToPdf(eps,{engine,budget:1}));
  }
});
test('EPS boundary failures are explicit',async () => {
  assert.throws(()=>inspectEps('showpage'));
  for (const bad of ['showpage',eps+'\u2603',eps.replace('28 16','12 16'),
      eps.replace('28 16','30000 16'),new Uint8Array(16*1024*1024+1)]) {
    await assert.rejects(convertEpsToPdf(bad));
  }
  await assert.rejects(convertEpsToPdf(eps,{engine:'native'}));
  await assert.rejects(convertEpsToPdf(eps,{budget:0}));
  for (const engine of ['js','wasm']) {
    await assert.rejects(convertEpsToPdf(eps,{engine,fonts:{'bad:name':new Uint8Array(1)}}),TypeError);
    await assert.rejects(convertEpsToPdf(eps,{engine,fonts:{Helvetica:new Uint8Array(1_000_001)}}),RangeError);
  }
});

test('Wasm-only converter snapshots its profile and isolates jobs and renderers', async () => {
  const {createEpsConverter} = await import('./eps-only.js');
  const rgb = new Uint8Array(48);
  for (let i=0; i<48; i+=3) rgb[i] = 255;
  const convert = await createEpsConverter({cmykTable:{grid:2,rgb}});
  rgb.fill(0);
  const scene = '%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 24 24\n' +
    '1 0 0 0 setcmykcolor 0 0 24 24 rectfill showpage';
  const red = convert(scene);
  const plain = await convertEpsToPdf(scene,{engine:'wasm'});
  assert.notDeepEqual(red,plain);
  assert.match(Buffer.from(red).toString('latin1'),/1(?:\.0+)? 0(?:\.0+)? 0(?:\.0+)? rg/);
  assert.throws(()=>convert(scene,{budget:0}),RangeError);
  const bytes = Buffer.from('xx'+scene+'yy','latin1');
  assert.deepEqual(convert(bytes.subarray(2,-2)),red);
  await assert.rejects(createEpsConverter({cmykTable:{grid:2,rgb:rgb.subarray(1)}}),RangeError);
});

test('URW Latin mapping covers all twelve styles without implicit substitutes', async () => {
  const {standardLatinFonts} = await import('./eps-only.js');
  const files = {};
  for (const family of ['NimbusSans','NimbusRoman','NimbusMonoPS'])
    for (const style of ['Regular','Bold','Italic','BoldItalic'])
      files[family+'-'+style+'.otf'] = Uint8Array.of(Object.keys(files).length);
  const fonts = standardLatinFonts(files);
  assert.deepEqual(Object.keys(fonts),[
    'Helvetica','Helvetica-Bold','Helvetica-Oblique','Helvetica-BoldOblique',
    'Times-Roman','Times-Bold','Times-Italic','Times-BoldItalic',
    'Courier','Courier-Bold','Courier-Oblique','Courier-BoldOblique']);
  assert.equal(fonts.Helvetica,files['NimbusSans-Regular.otf']);
  assert.equal(fonts['Courier-BoldOblique'],files['NimbusMonoPS-BoldItalic.otf']);
  assert.deepEqual(standardLatinFonts({}),{});
  assert.throws(()=>standardLatinFonts({'../NimbusSans-Regular.otf':fonts.Helvetica}),TypeError);
  assert.throws(()=>standardLatinFonts({'NimbusSans-Regular.otf':new Uint8Array()}),TypeError);
});

test('language profiles select syntax and operator visibility per SVG job', () => {
  for (const fn of [renderSvg, wasm.renderSvg]) {
    const draw = ' {0 0 moveto 10 10 lineto stroke} if';
    for (const languageLevel of [0, 4, '2', null, 2.5])
      assert.throws(() => fn('', {...options, languageLevel}), RangeError);
    assert.match(fn('/languagelevel where {pop false} {true} ifelse' + draw, {...options, languageLevel:1}), /<path /);
    assert.throws(() => fn('<< >>', {...options, languageLevel:1}));
    assert.match(fn('languagelevel 2 eq /shfill where {pop false} {true} ifelse and' + draw,
      {...options, languageLevel:2}), /<path /);
    assert.throws(() => fn('clipsave', {...options, languageLevel:2}));
    assert.match(fn('clipsave cliprestore languagelevel 3 eq' + draw, {...options, languageLevel:3}), /<path /);
    assert.match(fn('/internaldict where {pop true} {false} ifelse' + draw, options), /<path /);
  }
});
