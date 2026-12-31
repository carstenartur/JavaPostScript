import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {manifest,masks,maskPixels,indexJob} from './site/compare-job-index.js';

assert.deepEqual(masks(' 1,0,1,1; 0 1 1 1',2,2),[[1,0,1,1],[0,1,1,1]]);
assert.deepEqual([...maskPixels(new Uint8ClampedArray(16),2,[[1,0,1,1]])],
  [0,0,0,0,255,255,255,255,0,0,0,0,0,0,0,0]);
for (const invalid of ['-1,0,1,1','1,0,2,2','1.5,0,1,2','0,0,0,1',';','0,0,1,1;'.repeat(33)]) {
  assert.throws(() => masks(invalid,2,2),/rectangles/);
}
const stub = {version:1,format:'afp',width:1,height:1,dpi:72,sha256:['0'.repeat(64)]};
assert.deepEqual(manifest(stub,1,1,[]),stub.sha256);
for (const invalid of [{format:'pdf'},{version:2},{dpi:600},{width:5},{height:2},
  {sha256:['000']},{sha256:[]},{ignore:[[0,0,1,1]]}]) {
  assert.throws(() => manifest({...stub,...invalid},1,1,[]),/manifest/);
}

const vm = {
  trySelectRasterPage:n=>n===1 ? 0 : -1,
  canAdvanceRasterJob:()=>true,
  copyRasterBand:(w,h,y,n,put)=>put(0,1,0xff0000ff)
};
const {index} = await indexJob(vm,1,1,{ignore:[]},()=>{});
assert.equal(index.sha256.length,1);
await assert.rejects(indexJob({...vm,trySelectRasterPage(n) {
  if (n>1) throw new Error('trailer');
  return 0;
}},1,1,{ignore:[]},()=>{}),/trailer/);

export async function testJobComparison(page) {
  await page.setViewportSize({width:1280,height:900});
  const file = (name,src) => ({name,mimeType:name.endsWith('.json') ? 'application/json' :
    'application/postscript',buffer:Buffer.from(src)});
  const square = rgb=>rgb+' setrgbcolor 0 0 90 90 rectfill showpage\n';
  const red=square('1 0 0'), green=square('0 1 0'), blue=square('0 0 1');
  const second=page.locator('#second'), compare=page.locator('#compareJobs');
  const ready=async pattern=>{
    await page.locator('#reviewStatus').filter({hasText:pattern}).waitFor();
    await page.waitForFunction(()=>document.querySelector('#cancelReview').hidden);
  };
  await page.locator('#jobFile').setInputFiles(file('before.ps',red+blue));
  await page.locator('#jobStatus').filter({hasText:'Ready'}).waitFor();
  await page.locator('#preview').click();
  await page.locator('#jobStatus').filter({hasText:'Page 1 ·'}).waitFor();
  await page.locator('#comparison').evaluate(e=>e.open=true);
  await second.setInputFiles(file('after.ps',red+green+blue));
  await compare.click();
  await ready('2 matched pages');
  assert.match(await page.locator('#pairs option').first().textContent(),/INSERTED/);
  assert.match(await page.locator('#pairLabel').innerText(),/8100 changed pixels/);
  await page.locator('#pairMode').selectOption('split');
  assert.ok(await page.locator('#pairDivider').isVisible());
  await page.locator('#pairMode').selectOption('both');
  assert.ok(await page.locator('#pairSecond').isVisible());
  const exportFile = async button => {
    const download=page.waitForEvent('download');
    await page.locator(button).click();
    return readFile(await (await download).path(),'utf8');
  };
  const report=await exportFile('#saveReview');
  assert.match(report,/INSERTED/);
  assert.match(report,/data:image\/png/);
  await second.setInputFiles(file('similar.ps',red+square('0 0 .99')));
  await page.locator('#pairTolerance').fill('4');
  await compare.click();
  await ready('1 within tolerance 4');
  assert.match(await page.locator('#reviewStatus').textContent(),/0 differences/);
  assert.match(await exportFile('#saveReview'),/WITHIN_TOLERANCE/);
  await page.locator('#pairTolerance').fill('0');
  await second.setInputFiles(file('change.ps',red+green));
  await page.locator('#ignoreBoxes').fill('0,0,595,842');
  await compare.click();
  await ready('0 differences');
  const exported=JSON.parse(await exportFile('#saveManifest'));
  assert.equal(exported.sha256.length,2);
  await second.setInputFiles(file('keys.json',JSON.stringify({...exported,format:'afp'})));
  assert.ok(await page.locator('#compare').isDisabled());
  await compare.click();
  await ready('fingerprints only');
  assert.match(await page.locator('#reviewStatus').textContent(),/0 differences/);
  assert.ok(await page.locator('#pairDisplay').isHidden());
  await page.locator('#ignoreBoxes').fill('');
  assert.ok(await page.locator('#reviewResult').isHidden());
  await compare.click();
  await ready('Invalid comparison manifest');
  await second.setInputFiles(file('incomplete.ps',red+'unknownPostScriptToken'));
  await compare.click();
  await page.waitForFunction(()=>document.querySelector('#cancelReview').hidden);
  assert.ok(await page.locator('#reviewResult').isHidden());
  console.log('Whole-job comparison passed');
}
