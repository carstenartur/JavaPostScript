import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';

// Compare original PS in Ghostscript with full browser canvases, including white paper.
const mask = `20 20 scale << /ImageType 3 /InterleaveType 3
  /DataDict << /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 8
    /ImageMatrix [2 0 0 -1 0 1] /Decode [0 1] /DataSource <0040> >>
  /MaskDict << /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 1
    /ImageMatrix [2 0 0 -1 0 1] /Decode [0 1] /DataSource <40> >> >> image`;
const cases = {
  stencil: mask,
  binaryScope: "currentfile eexec d9d66f633cca5402f196613145c642cd623bef8a1a289a99fa95f24bfa5caf9975db24cb3db301968c960f633e05ae440cd01268\n{2 3 4 5 rectfill} if",
  hexDefinition: "currentfile eexec d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9\nx 42 eq {2 3 4 5 rectfill} if",
  stringDefinition: "<d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9> eexec x 42 eq {2 3 4 5 rectfill} if",
  cvnExecutable: "(add) cvx cvn xcheck {2 3 4 5 rectfill} if",
  cvnInterval: "(1add) cvx 1 3 getinterval cvn xcheck {2 3 4 5 rectfill} if",
  native12: "20 20 scale 2 1 12 [2 0 0 -1 0 1] <fff000555000fffaaa> false 3 colorimage",
  planar12: "20 20 scale 2 1 12 [2 0 0 -1 0 1] <fff000> <000fff> <555aaa> true 3 colorimage",
  vmAlias: "/a (hello) def save (ABCD) /ReusableStreamDecode filter a 1 4 getinterval readstring pop pop restore a (hABCD) eq {2 3 4 5 rectfill} if",
  binaryReject: "{<d9d66f6370d542d7d77710141aad74075a65e2f8f97e740d3d060fb7d056da29b1c3c1b2> eexec} stopped {clear 2 3 4 5 rectfill} if",
  binaryDefinition: 'currentfile eexec ' + Buffer.from("d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9", 'hex').toString('latin1') +
    '\n' + '0'.repeat(512) + '\npop\nx 42 eq {2 3 4 5 rectfill} if',
  radix: '16#A (2#11 rest) cvi 8#6 36#B rectfill',
  globalProc: 'save true setglobal { 2 3 6 8 rectfill } false setglobal exch restore dup gcheck {exec} {pop} ifelse',
  gray16: '20 20 scale 4 1 16 [4 0 0 -1 0 1] <00005555aaaaffff> image',
  color16: '20 20 scale 2 1 16 [2 0 0 -1 0 1] <ffff000000000000ffff0000> false 3 colorimage',
  patternComponents: '/p << /PatternType 1 /PaintType 2 /TilingType 1 /BBox [0 0 4 4] /XStep 4 /YStep 4 /PaintProc {pop 0 0 2 4 rectfill} >> matrix makepattern def [/Pattern /DeviceRGB] setcolorspace 0 1 0 p setcolor currentcolor pop pop 1 eq exch 0 eq and {0 0 12 8 rectfill} if',
  restoredUser: 'currentuserparams /VMThreshold get save 54321 setvmthreshold -1 vmreclaim << /JobName (x) >> setuserparams restore currentuserparams /VMThreshold get eq currentuserparams /JobName get length 0 eq and {3 4 5 6 rectfill} if',
  nameLength: '/ABCDE length /abc cvx length add 2 3 4 rectfill',
  oddHex: '(ABC) /ReusableStreamDecode filter 2 string readhexstring not exch length 1 eq and {2 3 4 5 rectfill} if',
  restoredModes: 'save true setpacking 3 setobjectformat true setglobal restore currentobjectformat 2 eq currentpacking not and currentglobal not and {2 2 7 9 rectfill} if',
  randomState: '1 srand rand 16807 eq rand 282475249 eq and {3 4 5 6 rectfill} if',
  byteName: '0 setobjectformat /A\x88B 6 def 2 3 A\x88B 9 rectfill',
  smoothMask: mask.replace('/MaskDict <<', '/MaskDict << /Interpolate true').replace('<0040>', '<0000>'),
  accent: readFileSync(new URL('./seac-fixture.ps', import.meta.url), 'ascii'),
  packed: 'true setpacking {1 2 7 9} dup cvlit eq {1 2 7 9 rectfill} if',
  packedInterval: '1 2 7 9 4 packedarray cvx 1 2 getinterval type /packedarraytype eq {2 4 6 8 rectfill} if',
  closeFilter: '/s (4142>) /ReusableStreamDecode filter def s << /CloseSource true >> /ASCIIHexDecode filter closefile s status not {1 2 7 9 rectfill} if',
  coarseRows: mask.replace('InterleaveType 3', 'InterleaveType 2')
    .replace('Height 1 /BitsPerComponent 8', 'Height 2 /BitsPerComponent 8')
    .replace('[2 0 0 -1 0 1]', '[2 0 0 -2 0 2]').replace(' /DataSource <40>', '').replace('<0040>', '<4000408040>'),
  blackStencil: '0 0 0 1 setcmykcolor 20 20 scale 2 2 true [2 0 0 -2 0 2] <8040> imagemask',
  liveProc: '/p { /p load 7 9 put 2 3 4 5 rectfill } def p',
  pageOffset: '<< /PageOffset [3 4] >> setpagedevice 1 7 10 5 rectfill',
  rowGrid: mask.replace('InterleaveType 3', 'InterleaveType 2')
    .replace('Width 2 /Height 1 /BitsPerComponent 1', 'Width 4 /Height 2 /BitsPerComponent 1')
    .replace('[2 0 0 -1 0 1] /Decode [0 1] /DataSource <40>', '[4 0 0 -2 0 2] /Decode [0 1]')
    .replace('<0040>', '<50a00040>'),
  subsVector: '/enc 256 array def 0 1 255 {enc exch /A put} for ' +
    '/F << /FontType 3 /FontName /F /FontMatrix [1 0 0 1 0 0] /FontBBox [0 0 4 6] /Encoding enc ' +
    '/BuildGlyph {pop pop 5 0 setcharwidth 0 0 4 6 rectfill} >> definefont pop ' +
    '/Comp << /FontType 0 /FontMatrix [1 0 0 1 0 0] /FMapType 6 /SubsVector <010080> ' +
    '/Encoding [0 1] /FDepVector [/F findfont /F findfont 2 scalefont] >> definefont setfont 1 1 moveto <004100c2> show',
  fineMask: mask.replace('Width 2 /Height 1 /BitsPerComponent 1', 'Width 4 /Height 1 /BitsPerComponent 1')
    .replace('[2 0 0 -1 0 1] /Decode [0 1] /DataSource <40>', '[4 0 0 -1 0 1] /Decode [0 1] /DataSource <50>'),
  coarseMask: mask.replace('Width 2 /Height 1 /BitsPerComponent 1', 'Width 1 /Height 1 /BitsPerComponent 1')
    .replace('[2 0 0 -1 0 1] /Decode [0 1] /DataSource <40>', '[1 0 0 -1 0 1] /Decode [0 1] /DataSource <00>'),
  byteView: '/s <000102> def 2 3 s 1 2 getinterval {s 2 9 put} forall rectfill',
  copyReset: '<< /NumCopies 2 >> setpagedevice << /NumCopies null >> setpagedevice /#copies 1 def 1 2 3 4 rectfill',
  rows: mask.replace('InterleaveType 3', 'InterleaveType 2').replace(' /DataSource <40>', '').replace('<0040>', '<400040>'),
  samples: mask.replace('InterleaveType 3', 'InterleaveType 1').replace(' /DataSource <40>', '')
    .replace('Component 1', 'Component 8').replace('<0040>', '<00000140>'),
  inverted: mask.replace('/Decode [0 1] /DataSource <40>', '/Decode [1 0] /DataSource <40>'),
  colorKey: '20 20 scale << /ImageType 4 /Width 2 /Height 1 /BitsPerComponent 8 /ImageMatrix [2 0 0 -1 0 1] /Decode [1 0] /MaskColor [0 40] /DataSource <20ff> >> image',
  procView: '/a [1 2 /add cvx] def /p a cvx def p pop a 0 8 put 2 3 p 6 rectfill',
  intervalExec: '/p {1 2 3} def /q /p load 1 2 getinterval def /q load 1 8 put 2 3 q rectfill',
  restore: '/a [1 2 /add cvx] def /p a cvx def save a 0 9 put p pop restore 1 1 p 6 rectfill',
  clip: '3 6 8 12 rectclip 1 0 0 setrgbcolor 0 0 20 20 rectfill',
  matrix: '10 4 translate 90 rotate 0 0 1 setrgbcolor 0 0 8 4 rectfill',
  hole: '0 0 moveto 20 0 lineto 20 20 lineto 0 20 lineto closepath 4 5 moveto 15 5 lineto 15 10 lineto 4 10 lineto closepath eofill',
  intervals: '/a [1 2 3 4] def a 1 2 getinterval 0 9 put 2 3 a 1 get 8 rectfill',
  filter: '20 20 scale 2 1 8 [2 0 0 -1 0 1] (00FF>) /ASCIIHexDecode filter image',
  device: '<< /PageSize [20 20] /Duplex true /Tumble true >> setpagedevice 0 1 0 setrgbcolor 2 2 11 15 rectfill'
};

export async function compareReference(page) {
  const size = 20;
  const table = process.env.POSTSCRIPT_CMYK_TABLE;
  const inputs = { ...cases };
  inputs.nearestMask = cases.smoothMask;
  if (table) {
    inputs.profileStencil = cases.blackStencil;
    inputs.profileVector = '0 0 0 1 setcmykcolor 2 3 10 8 rectfill';
    inputs.profileImage = '20 20 scale 2 1 8 [2 0 0 -1 0 1] <000000ff00000000> false 4 colorimage';
    inputs.profilePatches = '20 20 scale 2 2 8 [2 0 0 -2 0 2] <ff00000000ff00000000ff00336699cc> false 4 colorimage';
  }
  const outputs = await page.evaluate(async ({ cases, size, grid }) => {
    const { renderSvg, createWasmRenderer } = await import('/index.js');
    const wasm = await createWasmRenderer();
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = size;
    const ctx = canvas.getContext('2d', { willReadFrequently: true });
    const outputs = {};
    const cmykTable = grid ? { grid: 16, rgb: Uint8Array.from(atob(grid), c => c.charCodeAt(0)) } : undefined;
    for (const [name, ps] of Object.entries(cases)) {
      outputs[name] = [];
      for (const render of [renderSvg, wasm.renderSvg.bind(wasm)]) {
        const svg = render(ps, { width: size, height: size, maskSampling: name === 'nearestMask' ? 'nearest' : 'honor', cmykTable: name.startsWith("profile") ? cmykTable : undefined });
        const img = new Image();
        img.src = URL.createObjectURL(new Blob([svg], { type: 'image/svg+xml' }));
        try {
          await img.decode();
          ctx.fillStyle = 'white';
          ctx.fillRect(0, 0, size, size);
          ctx.drawImage(img, 0, 0, size, size);
          outputs[name].push([...ctx.getImageData(0, 0, size, size).data].filter((_, i) => i % 4 !== 3));
        } finally { URL.revokeObjectURL(img.src); }
      }
    }
    return outputs;
  }, { cases: inputs, size, grid: table ? readFileSync(table).toString("base64") : null });
  for (const [name, ps] of Object.entries(inputs)) {
    const reference = (...flags) => {
      const ppm = execFileSync('gs', ['-q', '-dSAFER', '-dBATCH', '-dNOPAUSE', '-dFIXEDMEDIA',
      ...flags, '-r72', '-g20x20', '-sDEVICE=ppmraw', '-sOutputFile=-', '-'],
      { input: Buffer.from(ps + '\nshowpage\n', 'latin1'), timeout: 15000 });
      const start = ppm.length - size * size * 3;
      assert.match(ppm.toString('ascii', 0, start), /^P6\s+(?:#[^\n]*\n)*20 20\s+255\s$/);
      return ppm.subarray(start);
    };
    const managed = reference();
    // Portable DeviceCMYK is unprofiled. Check every channel against the
    // unprofiled conversion and separately require identical managed coverage.
    const rgb = name === 'blackStencil' ? reference('-dUseFastColor=true') : managed;
    assert.ok(rgb.some(value => value !== 255), name + ' blank reference');
    for (const [engine, pixels] of outputs[name].entries()) {
      assert.equal(pixels.length, rgb.length);
      const error = pixels.reduce((max, value, i) => Math.max(max, Math.abs(value - rgb[i])), 0);
      if (rgb !== managed) {
        const delta = pixels.reduce((max, value, i) => Math.max(max, Math.abs(value - managed[i])), 0);
        console.log(name, engine ? 'Wasm' : 'JS', 'managed max RGB difference', delta);
        for (let i = 0; i < pixels.length; i += 3) {
          const white = values => values[i] === 255 && values[i+1] === 255 && values[i+2] === 255;
          assert.equal(white(pixels), white(managed), 'managed stencil coverage');
        }
      }
      console.log(name, engine ? 'Wasm' : 'JS', 'max RGB error', error);
      if (name === 'smoothMask') {
        // Ghostscript keeps a hard edge at 72 dpi. Check agreement outside
        // the transition and verify the requested ramp independently.
        for (let y=0; y<size; y++) for (let x=0; x<size; x++) {
          const i=3*(y*size+x);
          const expected=Math.round(255*Math.max(0,Math.min(1,(x-4.5)/10)));
          for(let c=0;c<3;c++) assert.ok(Math.abs(pixels[i+c]-expected)<=1, name);
          if(x<5 || x>=15) assert.equal(pixels[i],rgb[i],name);
        }
      } else assert.equal(error, 0, name);
    }
  }
}
