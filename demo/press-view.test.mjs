import assert from 'node:assert/strict';
import {different} from './site/compare-job.js';
assert.ok(different([5,2,1,255],[3,2,1,255],0,1));
assert.ok(!different([5,2,1,255],[3,2,1,255],0,2));

export async function testPress(page) {
  const wait=text=>page.locator('#jobStatus').filter({hasText:text}).waitFor();
  await page.locator('#jobFile').setInputFiles({
    name:'trace.ps',mimeType:'application/postscript',
    buffer:Buffer.from('1 0 0 setrgbcolor 10 10 3 3 rectfill showpage 0 setgray 10 10 3 3 rectfill showpage')
  });
  await wait('Ready');
  await page.locator('#preview').click();
  await wait('Page 1 ·');
  await page.locator('#scan').click();
  await wait('Scan complete');
  await page.locator('#pressView>summary').click();
  assert.equal(await page.locator('#tracePages option').count(),2);
  assert.match(await page.locator('#origins button').first().textContent(),/Paint 1 · byte [0-9]+/);
  const pixel=()=>page.locator('#paper').evaluate(c=>[...c.getContext('2d').getImageData(11,c.height-11,1,1).data]);
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await page.locator('#proofMode').selectOption('Gray');
  await page.locator('#proof').click();
  assert.deepEqual(await pixel(),[54,54,54,255]);
  assert.match(await page.locator('#peak').textContent(),/200.000%/);
  await page.locator('#original').click();
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await page.locator('#colorLimit').fill('0');
  assert.equal(await page.locator('#tracePages option').count(),1);
  await page.locator('#profileCheck>summary').click();
  await page.locator('#profileCheck input[name=maxMarkedPercent]').fill('0');
  assert.match(await page.locator('#profileCheck output').textContent(),/2 sides failed/);
  const event=page.waitForEvent('download');
  await page.locator('#profileCheck button').click();
  assert.equal((await event).suggestedFilename(),'press.properties');
  console.log('Color review and preflight passed');
}
