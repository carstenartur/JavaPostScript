import assert from 'node:assert/strict';
import {layoutFamilies} from './site/form-view.js';
import {testTimings} from './timing-view.test.mjs';

const row=(number,family,regions,outliers=[])=>({number,forms:{family,regions,outliers}});
const rows=[row(1,1,'??'),row(2,2,'?..'),row(3,1,'FV'),row(4,1,'FV',[[1,1]]),row(5,0)];
const summary=layoutFamilies(rows);
assert.deepEqual(summary.layouts.get(1).pages,[1,3,4]);
assert.equal(summary.layouts.get(1).regions,'FV');
assert.equal(summary.recurring,1);
assert.deepEqual([...summary.alerts.get(1)],[1]);
assert.equal(summary.alerts.get(2).size,0);
assert.equal(summary.unclassified,1);
assert.equal(layoutFamilies([row(1,1,'?')]).alerts.size,0);
assert.ok(!layoutFamilies([...rows,row(6,1,'FV')]).alerts.has(1));

export async function testForms(page) {
  const block='0 setgray 10 750 560 15 rectfill ';
  const ps=block+'showpage\n'+block+'10 10 5 5 rectfill showpage\n'+block+'showpage\nshowpage';
  const wait=async text=>page.locator('#jobStatus').filter({hasText:text}).waitFor();
  await page.locator('#jobFile').setInputFiles({
    name:'forms.ps',mimeType:'application/postscript',buffer:Buffer.from(ps)
  });
  await wait('Ready');
  await page.locator('#preview').click();
  await wait('Page 1 ·');
  await page.locator('#scan').click();
  await wait('Scan complete');
  await testTimings(page);
  await page.locator('#formView').evaluate(host=>host.open=true);
  await page.locator('#formHighlight').waitFor();
  assert.equal(await page.locator('#formFamily option').count(),3);
  assert.match(await page.locator('#formView').textContent(),/2 pages to review/);
  const original=async()=>page.locator('#paper').evaluate(canvas=>canvas.toDataURL());
  await page.locator('#formAlerts').selectOption('2');
  await wait('Page 2 ·');
  const before=await original();
  await page.locator('#formMode').selectOption('rare');
  assert.equal(await page.locator('#formHighlight').evaluate(canvas=>
    canvas.getContext('2d').getImageData(12,canvas.height-12,1,1).data[3]>0),true);
  assert.equal(await original(),before);
  await page.locator('#formView').getByRole('button',{name:'Next in layout'}).click();
  await wait('Page 3 ·');
  await page.locator('#formFamily').selectOption('2');
  await wait('Page 4 ·');
  assert.ok(await page.locator('#formHighlight').isHidden());
  await page.locator('#exampleJob').click();
  await wait('Page 1 ·');
  assert.ok(await page.locator('#formView').isHidden());
  console.log('Recurring layouts passed');
}
