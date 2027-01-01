// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';

async function caret(page,word) {
  await page.locator('#code').evaluate((input,word)=>{
    const start=input.value.indexOf(word);
    input.setSelectionRange(start,start);
  },word);
}

async function operatorHelp(page) {
  await caret(page,'dup');
  await page.press('#code','Shift+F1');
  const card=page.locator('#operatorCard');
  assert.equal(await card.locator('b').innerText(),'dup');
  assert.equal(await card.locator('code').innerText(),'a → a a');
  const java=card.locator('a[href*=".java#L"]');
  assert.equal(await java.count(),0);
  await page.check('#javaDetails');
  assert.match(await java.getAttribute('href'),/OperandStack\.java#L\d+$/);
  assert.match(await card.innerText(),/duplicate\(\)/);
  // Move over the textarea, whose syntax overlay is transparent to pointers.
  await page.locator('#code').scrollIntoViewIfNeeded();
  const token=await page.locator('#colors span').filter({hasText:/^mul$/}).boundingBox();
  await page.mouse.move(token.x+token.width/2, token.y+token.height/2);
  await card.locator('b').filter({hasText:/^mul$/}).waitFor();
  await page.uncheck('#javaDetails');
  await page.click('#operatorHelp summary');
}

async function levels(page,waitFor) {
  await page.fill('#code','1 2 3 4 rectfill');
  await page.selectOption('#languageLevel','1');
  await page.click('#check');
  assert.match(await page.locator('#problems .info').innerText(),/rectfill.*Level 2/);
  assert.equal(await page.locator('#levelReport').isVisible(),false);
  assert.equal(await page.locator('#position').textContent(),'');
  await page.click('#runLevels');
  await page.waitForFunction(()=>document.querySelectorAll('#levelReport > div').length===3 &&
    !document.querySelector('#levelReport').textContent.includes('Running'),null,{timeout:18000});
  const rows=await page.locator('#levelReport > div').allTextContents();
  assert.match(rows[0],/Level 1.*undefined.*rectfill/);
  for (const row of rows.slice(1)) assert.match(row,/Completed.*0 operands.*1 mark/);
  await page.click('#levelReport .error');
  assert.equal(await page.locator('#code').evaluate(c=>c.value.slice(c.selectionStart,c.selectionEnd)),'rectfill');
  await page.click('#run');
  await page.waitForSelector('output.error');
  assert.match(await page.locator('#status').innerText(),/undefined.*rectfill/);
  await page.click('#stepInspector > details > summary');
  assert.match(await page.locator('#stepInspector .step-view').innerText(),/undefined.*rectfill/);
  await page.click('#stepInspector > details > summary');
  await page.selectOption('#languageLevel','2');
  assert.equal(await page.locator('#levelReport').isVisible(),false);
  await page.click('#run');
  await waitFor('Finished');
  assert.equal(await page.locator('#save').isVisible(),true);
  await page.selectOption('#languageLevel','0');
}

// Enter and leave with debugging enabled. Each backend uses a fresh worker.
export async function testDebugSession(page,waitFor,engine) {
  const stack=()=>page.locator('#stack li').allTextContents();
  const session=()=>page.locator('#sessionStatus').textContent();
  async function move(id,next) {
    await page.click('#'+id);
    await waitFor(next);
  }
  await page.selectOption('#engine',engine);
  await page.fill('#code','1 2 add /sq {dup mul} def sq 4 sq add');
  await move('first','Step 0 ');
  assert.equal(await session(),'Replayed');
  await operatorHelp(page);
  await move('step','Next 2');
  assert.equal(await session(),'Resumed');
  await move('step','Next add');
  await move('step','Next /sq');
  await move('back','Next add');
  await move('back','Next 2');
  assert.equal(await session(),'Cached');
  // The live cursor was already past add. Continuing from an older cached
  // frame must still hit the intervening breakpoint.
  await caret(page,'add');
  await move('until','Breakpoint · Next add');
  assert.deepEqual(await stack(),['2','1']);
  await caret(page,'sq 4');
  await move('until','Breakpoint · Next sq');
  await move('over','Next 4');
  assert.deepEqual(await stack(),['9']);
  await move('step','Next sq');
  await move('step','Next dup');
  assert.equal(await page.locator('#calls li').count(),1);
  await move('out','Next add');
  assert.deepEqual(await stack(),['16','9']);
  assert.equal(await page.locator('#out').isDisabled(),true);
  await move('continue','Finished');
  assert.deepEqual(await stack(),['25']);

  await page.fill('#code','/cube {dup square mul} def /square {dup mul} def /outer {cube 1 add} def 3 outer 2 add');
  await move('first','Step 0 ');
  await caret(page,'dup mul');
  await move('until','Breakpoint · Next dup');
  assert.equal(await page.locator('#calls li').count(),3);
  await move('step','Next mul');
  assert.equal(await session(),'Resumed');
  assert.deepEqual(await stack(),['3','3','3']);
  // Both square and cube stop on mul. Wait for the return event before reading the caller.
  await move('out','Call depth · Next mul');
  assert.equal(await session(),'Resumed');
  assert.equal(await page.locator('#calls li').count(),2);
  assert.deepEqual(await stack(),['9','3']);
  await move('out','Next 1');
  assert.equal(await session(),'Resumed');
  await move('out','Next 2');
  assert.equal(await session(),'Resumed');
  await move('continue','Finished');
  assert.deepEqual(await stack(),['30']);

  await page.fill('#code','0 2 {1 add} repeat 7');
  await move('first','Step 0 ');
  await caret(page,'1 add');
  await move('until','Breakpoint · Next 1');
  await move('step','Next add');
  assert.equal(await session(),'Resumed');
  await move('step','Next 1');
  assert.equal(await session(),'Resumed');
  assert.deepEqual(await stack(),['1']);
  await move('out','Next 7');
  assert.equal(await session(),'Resumed');
  assert.deepEqual(await stack(),['2']);

  await page.fill('#code','1 2 moveto 3 4 lineto {add} {mul} {} {} pathforall 9');
  await move('first','Step 0 ');
  await caret(page,'add');
  await move('until','Breakpoint · Next add');
  await move('step','Next mul');
  assert.equal(await session(),'Resumed');
  await move('out','Next 9');
  assert.equal(await session(),'Resumed');
  assert.deepEqual(await stack(),['12','3']);

  await page.fill('#code','/x 12 def /x 36 def /v 1 array def v 0 x put v 0 get');
  await move('first','Step 0 ');
  await page.click('#debugWatch summary');
  await page.selectOption('#watchAccess','WRITE');
  await page.fill('#watchKey','x');
  await move('continue','write x · Next /x');
  assert.match(await page.locator('#bindings').innerText(),/x = 12/);
  await move('continue','write x · Next /v');
  await page.click('#stepInspector > details > summary');
  const latest=page.locator('#stepInspector .step-event').first();
  assert.equal(await latest.locator('.event-values').innerText(),'12 → 36');
  await page.selectOption('#watchAccess','MUTATE');
  await page.fill('#watchKey','v');
  await move('continue','mutate v · Next v');
  assert.equal(await latest.locator('.event-values').innerText(),'null → 36');
  await latest.getByRole('button',{name:/Watch storage #/}).click();
  assert.match(await page.inputValue('#watchKey'),/^#\d+$/);
  await page.selectOption('#watchAccess','READ');
  await page.fill('#watchKey','v');
  await move('continue','read v · Next 0');
  await page.selectOption('#watchAccess','NONE');
  await page.fill('#watchKey','');
  await move('continue','Finished');
  assert.deepEqual(await stack(),['36']);
  await page.click('#stepInspector > details > summary');
  await page.click('#debugWatch summary');
  await levels(page,waitFor);
  console.log('Debug sessions, watches, operator help and language levels passed',engine);
}
