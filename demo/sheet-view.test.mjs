import assert from 'node:assert/strict';
import {sheetPairs,recipientConflicts} from './site/sheet-view.js';

const page = (n,number,back,sides='LONG_EDGE',width=612) =>
  ({number:n,sheet:{number,back,sides,width,height:792}});
const pages = [
  page(1,1,false,'UNSPECIFIED'), page(2,2,false), page(3,2,true),
  page(4,3,false), page(5,4,false,'SHORT_EDGE'), page(6,4,true,'SHORT_EDGE')
];
assert.deepEqual(sheetPairs(pages).map(s=>[s.front.number,s.back?.number]),
  [[1,undefined],[2,3],[4,undefined],[5,6]]);
assert.deepEqual(recipientConflicts(pages,'1, 3, 3  4 6'),[3,6]);
assert.deepEqual(recipientConflicts(pages,'1 2 4 5'),[]);
assert.deepEqual(recipientConflicts(pages,''),[]);
for (const input of ['0','7','2.1','1/2','1,,']) assert.equal(recipientConflicts(pages,input),null);
const front = page(1,1,false);
assert.throws(()=>sheetPairs([page(1,2,false)]),/Missing sheet/);
assert.throws(()=>sheetPairs([page(1,1,true)]),/Incompatible back/);
assert.throws(()=>sheetPairs([front,page(2,1,true,'SHORT_EDGE')]),/Incompatible back/);
assert.throws(()=>sheetPairs([front,page(2,1,true,'LONG_EDGE',595)]),/Incompatible back/);
assert.throws(()=>sheetPairs([front,page(2,1,true),page(3,1,true)]),/Incompatible back/);

export async function testSheetView(page) {
  const wait = text => page.waitForFunction(text => {
    const status = document.getElementById('jobStatus');
    if (status.classList.contains('error')) throw new Error(status.textContent);
    return status.textContent.includes(text);
  },text,{timeout:20000});
  await page.locator('#jobFile').setInputFiles({
    name:'duplex.ps',mimeType:'application/postscript',buffer:Buffer.from(
      '%!PS\n<< /Duplex true /Tumble false >> setpagedevice\n' +
      '30 30 25 25 rectfill showpage\nshowpage\n50 50 25 25 rectfill showpage\n')
  });
  await wait('Ready');
  await page.click('#preview');
  await wait('Page 1');
  await page.click('#scan');
  await wait('Scan complete');
  const panel = page.locator('#sheetView');
  await panel.evaluate(details=>details.open=true);
  const turn = panel.getByRole('button',{name:'Turn over'});
  await turn.waitFor();
  assert.match(await panel.innerText(),/Sheet 1 of 2.*long edge/);
  assert.match(await panel.innerText(),/Back 2 · blank/);
  await panel.getByLabel('Planned trays',{exact:false}).fill('1=2, 2=3');
  assert.match(await panel.innerText(),/tray 2 × 1 · tray 3 × 1/);
  await panel.getByLabel('Recipient start pages').fill('1, 2');
  assert.match(await panel.innerText(),/Recipient starts on a back at page 2/);
  await turn.click();
  await wait('Page 2');
  assert.equal(await panel.locator('.sheet-pair canvas').count(),2);
  assert.match(await panel.locator('[aria-current]').textContent(),/Back 2/);
  await panel.getByRole('button',{name:'Next',exact:true}).click();
  await wait('Page 3');
  assert.match(await panel.innerText(),/Blank back/);
  assert.ok(await turn.isDisabled());
  await panel.evaluate(details=>details.open=false);
}
