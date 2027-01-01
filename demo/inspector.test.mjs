// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';
import {matches,movement} from './site/inspector.js';

// Equal values do not have equal provenance. Moves keep their occurrence IDs.
const a = {id:1,value:'12'}, b = {id:2,value:'12'};
const transition = (before,after)=>movement({before,after});
assert.deepEqual(transition([a,b],[b,a]),[
  {from:1,to:0,id:2,derived:false}, {from:0,to:1,id:1,derived:false}
]);
assert.deepEqual(transition([a,b],[{id:3,value:'144',parents:[1,2]}]),[
  {from:0,to:0,id:1,derived:true}, {from:1,to:0,id:2,derived:true}
]);
const original = {id:4,object:1}, copy = {id:5,object:1,parents:[4]};
assert.deepEqual(transition([original],[copy,original]),[
  {from:0,to:0,id:4,derived:true}, {from:0,to:1,id:4,derived:false}
]);
assert.equal(transition([copy,original],[copy,original]).filter(e=>e.derived).length,0);
assert.deepEqual(transition([{id:0}],[{id:0}]),[]);
assert.deepEqual(transition([a],[{id:7,parents:[42]}]),[]);
const scope = {name:'userdict',entries:['xx = 3','x = 36']};
assert.deepEqual(matches([scope,{name:'dict',entries:['x = 12']}],'x'),[
  {scope:'dict [1]',value:'12'}, {scope:'userdict [0]',value:'36'}
]);
assert.deepEqual(matches([{name:'dict',entries:['<restricted>']}],'x'),
  [{scope:'dict [0]',value:'<restricted>'}]);
assert.equal(matches(Array(100).fill(scope),'x').length,32);

// Both real browser engines pause immediately after Stack lab's first mul.
export async function testInspector(page) {
  const panel = page.locator('#stepInspector');
  const toggle = panel.locator('.step-details > summary');
  await toggle.click();
  const slots = panel.locator('.slot-column');
  const top = slots.last().locator('.flow-slot').first();
  assert.equal(await top.locator('bdi').innerText(),'144');
  assert.match(await top.innerText(),/integertype/);
  assert.deepEqual(await slots.first().locator('.slot-text bdi').allTextContents(),['12','12','/side']);
  assert.equal(await panel.locator('svg .derived').count(),2);
  await top.click();
  assert.match(await panel.locator('.slot-info').innerText(),/From S\d+, S\d+/);
  assert.ok(await panel.locator('.flow-detail').getByRole('button',{name:/Show L/}).isVisible());
  await panel.locator('button[data-page=memory]').click();
  assert.ok(await panel.locator('.step-facts dt').count());
  await panel.locator('button[data-page=events]').click();
  await toggle.click();
}
