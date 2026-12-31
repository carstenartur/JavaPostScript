import assert from 'node:assert/strict';
import {snapshot,record,changes} from './site/frame-history.js';

const program = {line:offset=>offset+1,toEditor:offset=>offset};
const frame = {
  step:2, offset:1, next:'def', count:1, dicts:2, depth:1, remaining:35,
  color:'0 0 0', matrix:'1 0 0 1 0 0', width:'1', stack:['3'],
  calls:[{at:0,name:'square',index:1,length:3}],
  scopes:[{name:'userdict',entries:['x = 2','z = (a = b)']}],svg:'<svg/>'
};
const before = snapshot(frame,program);
const after = snapshot({...frame, matrix:'1 0 0 1 5 5',stack:['4'],calls:[],
  scopes:[{name:'userdict',entries:['x = 3','y = 9','z = (a = b)']}]},program);
const delta = changes(before,after);
assert.match(delta,/CTM.* → .*5 5/);
assert.match(delta,/Operand 1.*3 → 4/);
assert.match(delta,/Call 1.*square.*L1.* → —/);
assert.match(delta,/userdict\[0\] \/x.*2 → 3/);
assert.match(delta,/\/y.*— → 9/);
assert.doesNotMatch(delta,/\/z/);
assert.equal(changes(before,before),'No visible state changes.');
const frames = [];
for (let i=0;i<60;i++) record(frames,{...before,step:i});
assert.equal(frames.length,48);
assert.equal(frames[0].step,12);
record(frames,{cost:3500000});
record(frames,{cost:3500000});
assert.equal(frames.length,1);

// Call after Stack lab has reached the end and its preview has loaded.
export async function testFrameHistory(page,waitFor) {
  await page.click('#timeline summary');
  await page.selectOption('#frameFrom','0');
  assert.match(await page.textContent('#frameChanges'),/\/side.*144/);
  await page.click('#framePick');
  await page.locator('#image').evaluate(image => {
    const rect = image.getBoundingClientRect();
    image.dispatchEvent(new MouseEvent('click',{bubbles:true,
      clientX:rect.left+rect.width*.625,clientY:rect.top+rect.height*.375}));
  });
  await page.waitForFunction(()=>document.querySelector('#framePixels button') &&
    !document.querySelector('#framePixels').textContent.includes('…'));
  const samples = await page.locator('#framePixels button').allTextContents();
  assert.match(samples[0],/#ffffff/);
  assert.match(samples.at(-1),/#[0-9a-f]{6}/);
  assert.doesNotMatch(samples.at(-1),/#ffffff/);
  await page.selectOption('#frameTo','0');
  await page.click('#frameReplay');
  await waitFor('Step 0 ');
  await page.click('#frameClear');
  assert.equal(await page.locator('#framePixels button').count(),0);
  await page.click('#timeline summary');
}
