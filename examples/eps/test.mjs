import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {withEpsFigures} from './glyphtex.mjs';
import {previewEps} from './reana.mjs';

const data = await readFile('target/eps-cases/science/type3.eps');
const text = String.raw`\includegraphics[width=5cm]{plots/a.eps} % \includegraphics{plots/a.eps}`;
const files = [{name:'main.tex',text},{name:'plots/a.eps',data}];
const result = await withEpsFigures(files);
assert.equal(result[0].text,text.replace('a.eps','a.pdf'));
assert.equal(files[0].text,text);
assert.equal(result[2].name,'plots/a.pdf');
assert.equal(Buffer.from(result[2].data).toString('ascii',0,5),'%PDF-');
await assert.rejects(withEpsFigures(result),/conflict/);
await assert.rejects(withEpsFigures([{name:'../a.eps',data}]),/relative/);
await assert.rejects(withEpsFigures(files,{signal:AbortSignal.abort()}),{name:'AbortError'});
assert.throws(()=>previewEps({size:20_000_000}),/16 MiB/);
console.log('GlyphTeX compile copy and REANA size gate passed');
