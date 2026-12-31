import assert from 'node:assert/strict';
import { delimiter } from 'node:path';
import { readFile, mkdir, writeFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
import { convertEpsToPdf, inspectEps, standardLatinFonts } from '../../browser/index.js';

const javaPath = ['target/classes', (await readFile('target/core.cp', 'utf8')).trim()].join(delimiter);
const groups = JSON.parse(await readFile(new URL('./cases.json', import.meta.url)));
const dir = 'target/eps-regression';
const fontPath = process.env.POSTSCRIPT_SANS;
if (!fontPath) throw Error('Set POSTSCRIPT_SANS to a local Helvetica-compatible sfnt');
const mapped = standardLatinFonts({'NimbusSans-Regular.otf':await readFile(fontPath)});
const control = process.env.POSTSCRIPT_CONTROL_SANS;
const liberation = control ? await readFile(control) : undefined;
console.log('For the text fixture only, map Helvetica to',fontPath);
await mkdir(dir, {recursive:true});
const errors = [];
for (const {group,files} of groups) {
  for (const {name,box} of files) {
    const file = 'target/eps-cases/' + group + '/' + name;
    const input = new Uint8Array(await readFile(file));
    try {
      const {postScript,offset,preview,viewport} = inspectEps(input);
      assert.equal(offset, group === 'cassandra' ? 30 : 0);
      assert.equal(preview?.format, group === 'cassandra' ? 'tiff' : undefined);
      if (preview) {
        assert.match(Buffer.from(preview.bytes).toString('ascii', 0, 2), /^(II|MM)$/);
        assert.ok(postScript.length < input.length - 30);
      }
      const {x,y,width,height} = viewport;
      [x,y,width,height].forEach((value,i) => assert.ok(Math.abs(value-box[i]) < 0.00001, name));
    } catch (e) { errors.push([name,'directory',e.message]); }
    for (const engine of ['java','js','wasm']) {
      const out = dir + '/' + name + '.' + engine;
      try {
        if (engine === 'java') {
          execFileSync('java',['-Xmx256m','-Djava.awt.headless=true','-cp',javaPath,
            'io.github.carstenartur.postscript.render.EpsPdfCli',file,out+'.pdf'],{timeout:15000});
        } else {
          const fonts = name === 'import_eps_text.eps' ? mapped : undefined;
          await writeFile(out+'.pdf',await convertEpsToPdf(input,{engine,fonts}));
          if (fonts && liberation) {
            const comparison = await convertEpsToPdf(input,{engine,fonts:{Helvetica:liberation}});
            await writeFile(out+'.control.pdf',comparison);
          }
          // A per-job font must never leak to the next caller or a benchmark.
          if (fonts) await assert.rejects(convertEpsToPdf(input,{engine}),
            error => String(error?.message ?? error).includes('Helvetica'));
        }
        // Unpainted paper is transparent. Even all-white artwork must leave an alpha mask.
        execFileSync('gs',['-q','-dSAFER','-dBATCH','-dNOPAUSE','-dPDFSTOPONERROR',
          '-sDEVICE=pngalpha','-r144','-sOutputFile='+out+'-%d.png',out+'.pdf'],{timeout:15000});
        execFileSync('/usr/bin/python3',['integration/eps/check.py',out,...box.slice(2).map(String)]);
      } catch (e) { errors.push([name,engine,e.message]); }
    }
  }
  console.log(group,files.length,'EPS inputs checked on JVM, JS and Wasm GC');
}
assert.deepEqual(errors,[]);
