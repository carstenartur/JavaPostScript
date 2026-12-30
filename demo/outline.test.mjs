import assert from 'node:assert/strict';
import {outline} from './site/outline.js';

const lines = [
  '%!PS-Adobe-3.0', '%%Title: (Daily reports)', '%%Pages: (atend)',
  '%%Page: (One \\(copy\\)) 1', '%%PageMedia: A4',
  '%%BeginDocument: EPS', '%%Page: Nested 1', '%%EndDocument',
  '%%BeginResource: procset embedded', '%%Page: Font 1', '%%EndResource',
  '%%BeginData: 1 ASCII Lines', '%%Page: Ignore 2', '%%EndData',
  '%%BeginBinary: 16', '%%Page: Hidden 2', '%%EndBinary',
  '(Sample', '%%Page: Literal 2', ') pop', '<~', '%%Page: String 2', '~> pop',
  '%%Page: 2 2', '%%Trailer', '%%Pages: 2', '%%EOF'
];
for (const newline of ['\n','\r\n','\r']) {
  const tree = outline(lines.join(newline));
  assert.equal(tree.title, 'Daily reports');
  assert.deepEqual(tree.pages.map(p => p.label),['One (copy)','2']);
  assert.equal(tree.pages[0].media,'A4');
  assert.equal(tree.declared,2);
}
for (const bad of ['%%Page: fake 2', '%%BeginDocument: a', '%%EndDocument',
  '%%BeginData: 1 Bytes\n%%Page: fake 1', '%%BeginBinary: 42',
  '%%Pages: 2\n%%Page: only 1', '%%Page: ' + 'x'.repeat(4500) + ' 1']) {
  const tree = outline('%!PS-Adobe-3.0\n'+bad);
  assert.equal(tree.pages.length,0);
  assert.ok(tree.warning);
}
assert.equal(outline('2 { showpage } repeat').pages.length,0);
assert.equal(outline('%%Pages: 1000000000').pages.length,0);
assert.equal(outline('%%Page: (A\\040B) 1').pages[0].label,'A B');
console.log('DSC outline passed');
const sections = [
  '%!PS-Adobe-3.0', '%%BeginProlog', '%%BeginProcSet: prep 1 1', '%%EndProcSet', '%%EndProlog',
  '%%BeginSetup', '%%EndSetup', '%%Page: first 1',
  '%%BeginDocument: pasted.eps', '%%Page: inner 1', '%%BeginResource: font Example',
  '%%EndResource', '%%EndDocument', 'showpage', '%%Trailer', '%%EOF'
].join('\r\n');
const records = outline(sections).sections;
assert.deepEqual(records.map(x=>x.type),['Prolog','ProcSet','Setup','Document','Resource','Trailer']);
assert.equal(records[3].offset, sections.indexOf('%%BeginDocument'));
assert.equal(records[3].name,'pasted.eps');
assert.equal(records[4].page,1);
assert.equal(records.at(-1).page,undefined);
const clipped = outline('%%BeginFont: Demo\n%%EndFont\n'.repeat(800)+'%%Trailer\n');
assert.ok(clipped.truncated);
assert.equal(clipped.sections.length,256);
assert.equal(clipped.sections.at(-1).type,'Trailer');
console.log('Technical DSC sections passed');
