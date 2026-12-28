import assert from 'node:assert/strict';
import { readFile, mkdir, writeFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
import { convertEpsToPdf, inspectEps } from '../../browser/index.js';

const groups = JSON.parse(await readFile(new URL('./cases.json', import.meta.url)));
const dir = 'target/eps-regression';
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
          execFileSync('java',['-Xmx256m','-Djava.awt.headless=true','-cp','target/classes',
            'io.github.carstenartur.postscript.render.EpsPdfCli',file,out+'.pdf'],{timeout:15000});
        } else {
          await writeFile(out+'.pdf',await convertEpsToPdf(input,{engine}));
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
