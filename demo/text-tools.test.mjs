import assert from 'node:assert/strict';
import {searchText} from './site/text-query.js';

const pages=[
  {number:1,text:'ABC 44\n[abc]',heading:'ABC 44',group:'abc #'},
  {number:2},
  {number:3,text:'ABC 5',heading:'ABC 5',group:'abc #'}
];
const search=(term,regex=false,mode='find',limit)=>searchText(pages,term,regex,mode,limit);
assert.deepEqual(search('[ABC]').hits,[{number:1,start:7,end:12,label:'ABC 44'}]);
assert.equal(search('abc').hits.length,3);
assert.equal(search('abc',false,'headings').hits.length,2);
assert.deepEqual(search('',false,'group').hits.map(hit=>hit.label),['abc #','abc #']);
assert.deepEqual(search('ABC (\\d+)',true,'group').hits.map(hit=>hit.label),['44','5']);
assert.equal(search('a',false,'find',1).capped,true);
assert.throws(()=>search('^',true),/consume/);
assert.throws(()=>search('(',true),SyntaxError);
assert.throws(()=>search('a'.repeat(161)),/160/);

import {resourceSummary} from './site/resource-tools.js';
{
  const face={name:'Fixed -> Courier',runs:1,mapped:3,missing:1,substituted:true};
  const page=number=>({number,resourceAudit:{fonts:[face],images:1,argbBytes:16,largestArgbBytes:16}});
  const report=resourceSummary([page(1),{number:2},page(3)]);
  assert.equal(report.truncated,true);
  assert.equal(report.bytes,32);
  assert.equal(report.largestPage,1);
  assert.deepEqual(report.fonts,[{...face,runs:2,mapped:6,missing:2,pages:[1,3]}]);
}

export async function testTextTools(page,base) {
  await page.setViewportSize({width:1280,height:900});
  await page.goto(base);
  await page.getByRole('link',{name:'Print jobs'}).click();
  const status=async text=>page.locator('#jobStatus').filter({hasText:text}).waitFor({timeout:20000});
  await status('Page 1');
  // Self-contained Type 1 fixture. No host font or OCR required.
  const source=`/tri <8b990d8b8b15919705917f05090e> def
  /F << /FontName /F /FontType 1 /FontMatrix [1 0 0 1 0 0]
  /Encoding [/A /B /one /two] /Private << /lenIV -1 >>
  /CharStrings << /A tri /B tri /one tri /two tri >> >> definefont setfont
  30 180 moveto <000102> show showpage 30 180 moveto <000103> show showpage`;
  await page.locator('#jobFile').setInputFiles({
    name:'mapped.ps',mimeType:'application/postscript',buffer:Buffer.from(source)
  });
  await status('Ready');
  await page.locator('#scan').click();
  await status('Page 1');
  const panel=page.locator('#textTools > details').first();
  await panel.locator('summary').click();
  const input=panel.locator('#findText');
  await input.fill('ab2');
  await input.press('Enter');
  await panel.locator('.textMatches button').filter({hasText:'AB2'}).click();
  await status('Page 2');
  await page.locator('#textHighlight').waitFor({state:'visible'});
  await input.fill('');
  await panel.locator('select').selectOption('group');
  await panel.locator('form button').click();
  await panel.locator('.textMatches summary').filter({hasText:'ab# (2)'}).waitFor();
  assert.ok(await page.locator('#textHighlight').isHidden());
  const resources=page.locator('#textTools > details').last();
  await resources.locator(':scope > summary').click();
  await resources.locator('.textMatches summary').filter({hasText:'F · 2 pages'}).click();
  assert.match(await resources.innerText(),/6 mapped/);
}
