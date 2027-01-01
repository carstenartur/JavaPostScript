import {testPrinter} from './printer.test.mjs';
import {testConformance} from '../src/browser/test/conformance.mjs';
import {testPress} from './press-view.test.mjs';
import {testForms} from './form-view.test.mjs';
import {testJobComparison} from './compare-job.test.mjs';
import {testTextTools} from './text-tools.test.mjs';
import {testSheetView} from './sheet-view.test.mjs';
import {testFrameHistory} from './frame-history.test.mjs';
import {testInspector} from './inspector.test.mjs';
import {testDebugSession} from './debug-session.test.mjs';
import {testJobs} from "./jobs.test.mjs";
import {testLessons} from './lessons.test.mjs';
import { chromium } from '../browser/node_modules/playwright/index.mjs';
import assert from 'node:assert/strict';
import './language.test.mjs';
import './operator-help.test.mjs';
import './comparison.test.mjs';
import {testProfile} from './profile.test.mjs';
const browser = await chromium.launch({args: ['--disable-gpu'], executablePath: process.env.CHROMIUM_EXECUTABLE});
try {
  const page = await browser.newPage();
  page.on('pageerror', e => console.error(e.message));
  await page.goto(process.argv[2]);
  await testConformance(page);
  const check = async () => {
    await page.waitForFunction(() => !document.querySelector('#status').textContent.includes('…'));
    const message = await page.locator('#status').innerText();
    console.log(message);
    assert.match(message, /^Rendered/);
    await page.locator('img').evaluate(img => img.decode());
    assert.match(await page.locator('#save').getAttribute('href'), /^blob:/);
  };
  await check();
  for (const engine of ['js', 'wasm']) {
    await page.selectOption('#engine', engine);
    for (const label of ['Orbit', 'Signal', 'Steps', 'Stack lab']) {
      await page.selectOption('#example', {label});
      await check();
    }
  }
  await page.fill('#code', 'thisOperatorDoesNotExist');
  await page.click('#run');
  await page.waitForSelector('output.error');
  assert.equal(await page.locator('#save').isVisible(), false);
  await page.setViewportSize({width: 375, height: 812});
  await page.click('#reset');
  await check();
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  await page.setViewportSize({width: 1320, height: 900});
  await page.selectOption('#example', {label: 'Stack lab'});
  await check();
  await page.check('#debug');
  const waitFor = async text => {
    await page.waitForFunction(t => document.querySelector('#position').textContent.includes(t)
      || document.querySelector('#status').classList.contains('error'), text, {timeout: 9000});
    assert.ok((await page.locator('#position').textContent()).includes(text),
      await page.locator('#status').textContent());
  };
  for (const engine of ['js', 'wasm']) {
    await page.selectOption('#engine', engine);
    await waitFor('Step 0 ');
    assert.equal(await page.locator('#colors .current').textContent(), '/square');
    await page.locator('#code').evaluate(input => {
      const start = input.value.indexOf('mul');
      input.setSelectionRange(start, start);
    });
    await page.click('#until');
    await waitFor('Next mul');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['12','12','/side']);
    await page.click('#step');
    await waitFor('Next def');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['144','/side']);
    await testInspector(page);
    await page.click('#back');
    await waitFor('Next mul');
    // Pause on the first new frame. A round trip through Playwright can
    // take longer than the 180 ms between two playback steps.
    await page.evaluate(() => {
      const position = document.querySelector('#position');
      const play = document.querySelector('#play');
      const observer = new MutationObserver(() => {
        observer.disconnect();
        if (play.textContent === 'Pause') play.click();
      });
      observer.observe(position,{childList:true});
    });
    await page.click('#play');
    await waitFor('Next def');
    assert.equal(await page.locator('#play').innerText(),'Play');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['144','/side']);
    await page.click('#run');
    await waitFor('Finished');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['72.0']);
    assert.match(await page.locator('#bindings').innerText(), /side = 144/);
    await page.locator('img').evaluate(img => img.decode());
    await testFrameHistory(page,waitFor);
    console.log('Debug replay passed', engine);
  }
  for (const engine of ['js','wasm']) await testDebugSession(page,waitFor,engine);
  // CRLF and non-UTF-8 input must keep source offsets aligned with the editor.
  const source = ['%!PS-Adobe-3.0 EPSF-3.0', '%%BoundingBox: (atend)', '% café',
    '20 dict begin', '0 1 14 { dup 4 string cvs cvn exch def } for',
    '/sq {dup mul} bind def', '2 {3 sq} repeat', 'end', '10 20 30 40 rectfill',
    '%%Trailer', '%%BoundingBox: 10 20 110 70'].join('\r\n');
  const file = (name, buffer) => page.setInputFiles('#file', {name, mimeType:'application/postscript', buffer});
  const caret = async word => page.locator('#code').evaluate((input, word) => {
    const index = input.value.lastIndexOf(word);
    input.setSelectionRange(index,index);
  }, word);
  for (const engine of ['js', 'wasm']) {
    await page.selectOption('#engine', engine);
    await file('drawing.eps', Buffer.from(source, 'latin1'));
    await page.getByText('Ready. Only run files you trust.').waitFor();
    assert.equal(await page.locator('#bounds').textContent(), '100 × 50 pt');
    assert.match(await page.inputValue('#code'), /café/);
    await caret('dup');
    await page.press('#code','F9');
    await caret('mul');
    await page.click('#toggle');
    assert.equal(await page.locator('.breakpoint').count(), 2);
    await page.click('#continue');
    await waitFor('Breakpoint · Next dup');
    assert.equal(await page.locator('#colors .current').textContent(), 'dup');
    assert.equal(await page.locator('#calls li').count(), 2);
    assert.match(await page.locator('#calls').innerText(), /sq.*L7/);
    assert.equal(await page.locator('#scopes option').count(), 4);
    assert.equal((await page.locator('#bindings').innerText()).split('\n').length, 16);
    await page.selectOption('#scopes','0');
    await page.fill('#filter','add =');
    assert.match(await page.locator('#bindings').innerText(), /add = add/);
    await page.selectOption('#speed','1000');
    await page.click('#play');
    await waitFor('Breakpoint · Next mul');
    assert.equal(await page.locator('#play').innerText(), 'Play');
    await page.click('#continue');
    await waitFor('Breakpoint · Next dup');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['3','9']);
    await page.click('#removeAll');
    await page.click('#continue');
    await waitFor('Finished');
    await page.locator('img').evaluate(img => img.decode());
    assert.equal(await page.locator("img").evaluate(img => img.naturalWidth / img.naturalHeight), 2);
    await file('arithmetic.ps',Buffer.from('/x 25 def 10 x 1 add mul'));
    await page.getByText('Ready. Only run files you trust.').waitFor();
    await page.click('#run');
    await waitFor('Finished');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['260']);
    console.log('Arithmetic stack example passed',engine);
    await file('local.ps',Buffer.from('%!PS\n1 2 add'));
    await page.getByText('Ready. Only run files you trust.').waitFor();
    await page.click('#run');
    await waitFor('Finished');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['3']);
    await file('binary.eps',Buffer.from([0xc5,0xd0,0xd3,0xc6]));
    await page.getByText(/Truncated DOS EPS header/).waitFor();
    assert.equal(await page.inputValue('#code'), '%!PS\n1 2 add');
    const bytes = Buffer.from(source,'latin1');
    const header = Buffer.alloc(30);
    header.writeUInt32BE(0xc5d0d3c6);
    header.writeUInt32LE(30,4);
    header.writeUInt32LE(bytes.length,8);
    header.writeUInt32LE(30+bytes.length,20);
    header.writeUInt32LE(4,24);
    header.writeUInt16LE(0xffff,28);
    await file('wrapped.eps',Buffer.concat([header,bytes,Buffer.from([73,73,42,0])]));
    await page.getByText(/DOS EPS · program at byte 30/).waitFor();
    assert.equal(await page.inputValue('#code'),source.replaceAll('\r\n','\n'));
    assert.match(await page.locator('#embedded').innerText(),/TIFF/);
    await page.click('#run');
    await waitFor('Finished');
    await page.locator('#image').evaluate(img => img.decode());
    assert.match(await page.locator('#bounds').textContent(),/100 × 50/);
    console.log('File, stack and breakpoint tests passed',engine);
  }
  await page.setViewportSize({width: 375, height: 812});
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  await page.fill('#code', '% note\n/a (text (nested)) def <4142> 16#ff 3.2e-2');
  await page.waitForSelector('#colors .string');
  assert.equal(await page.locator('#colors .number').count(), 2);
  assert.equal(await page.locator('#colors .string').count(), 2);
  assert.equal(await page.locator('#colors .comment').count(), 1);
  await page.fill('#code', '1 add');
  await page.click('#run');
  await page.waitForSelector('output.error');
  assert.match(await page.locator('#status').innerText(), /stackunderflow/);
  await page.uncheck('#debug');
  assert.equal(await page.locator('#inspector').isVisible(), false);
  await page.setViewportSize({width:1320,height:900});
  const editor = page.locator('#code');
  await editor.fill('/sq {\ndup mul\n} def');
  await page.click('#format');
  await page.waitForSelector('#undoFormat');
  assert.equal(await editor.inputValue(), '/sq {\n  dup mul\n} def');
  await page.click('#undoFormat');
  assert.equal(await editor.inputValue(), '/sq {\ndup mul\n} def');
  await page.check('#autoIndent');
  await editor.fill('4 {');
  await editor.press('End');
  await editor.press('Enter');
  assert.equal(await editor.inputValue(), '4 {\n  ');
  await page.click('#check');
  await page.waitForSelector('#problems .error');
  await page.click('#problems .error');
  assert.equal(await editor.evaluate(input => input.selectionStart), 2);
  await page.check('#live');
  await editor.fill('1 add');
  await page.waitForSelector('#problems .warning');
  assert.equal(await page.locator('#colors .issue-warning').textContent(), 'add');
  await page.uncheck('#live');
  assert.equal(await page.locator('#problems').isVisible(), false);
  const drawingInfo = text => page.waitForFunction(t => document.querySelector('#drawingInfo')
      .textContent.includes(t), text, {timeout:9000});
  for (const engine of ['js','wasm']) {
    await page.selectOption('#engine',engine);
    await page.selectOption('#example',{label:'Stack lab'});
    await check();
    await page.check('#trace');
    await page.click('#run');
    await drawingInfo('4 drawings');
    const preview = page.locator('#image');
    await preview.evaluate(img => img.decode());
    const box = await preview.boundingBox();
    await preview.click({position:{x:box.width/3,y:2*box.height/3}});
    await drawingInfo('Occurrence 3');
    assert.equal(await page.locator('.painted').textContent(),'rectfill');
    assert.match(await page.locator('#drawingInfo').innerText(),/repeat/);
    await page.locator('#selection').evaluate(img => img.decode());
    assert.equal(await page.locator('#save').getAttribute('href'), await preview.getAttribute('src'));
    await page.click('#beforeDrawing');
    await waitFor('Next rectfill');
    await drawingInfo('2 drawings');
    await page.click('#run');
    await waitFor('Finished');
    await caret('rectfill');
    await page.click('#findDrawing');
    await drawingInfo('Showing all 4');
    await page.click('#afterDrawing');
    await waitFor('Next 90');
    await drawingInfo('1 drawings');
    // Letterboxed EPS, negative origin, original CRLF offsets, two overlapping fills.
    const eps = ['%!PS','%%BoundingBox: -10 20 90 70','0 25 80 40 rectfill',
      '10 30 moveto 80 30 lineto 40 65 lineto closepath 1 setgray fill'].join('\r\n');
    await file('layers.eps',Buffer.from(eps,'latin1'));
    await page.getByText('Ready. Only run files you trust.').waitFor();
    await page.click('#run');
    await waitFor('Finished');
    await preview.evaluate(img => img.decode());
    await preview.click();
    await drawingInfo('Match 1/2');
    assert.equal(await page.locator('.painted').textContent(),'fill');
    assert.equal(await page.locator('.geometry').count(),4);
    await page.click('#nextDrawing');
    await drawingInfo('Match 2/2');
    assert.equal(await page.locator('.painted').textContent(),'rectfill');
    await editor.fill('clear');
    assert.equal(await page.locator('#selection').count(),0);
    assert.equal(await page.locator('#findDrawing').isDisabled(),true);
    await page.uncheck('#trace');
    await page.uncheck('#debug');
    console.log('Drawing inspection passed',engine);
  }
  for (const engine of ['js','wasm']) await testPrinter(browser,process.argv[2],engine);
  for (const engine of ['js','wasm']) await testProfile(browser,process.argv[2],engine);
  await testLessons(browser,process.argv[2]);
  await testJobs(page,process.argv[2]);
  await testJobComparison(page);
  await testForms(page);
  await testPress(page);
  await testSheetView(page);
  await testTextTools(page,process.argv[2]);
} finally {
  await browser.close();
}
