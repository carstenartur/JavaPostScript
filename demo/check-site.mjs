// Exercise the real published page in a fresh context. No intercepted requests.
import assert from 'node:assert/strict';
import {mkdir} from 'node:fs/promises';
import {chromium, webkit} from '../browser/node_modules/playwright/index.mjs';

const [base, revision, screenshots] = process.argv.slice(2).filter(arg => arg !== '--webkit');
const url = new URL(base);
if (revision) url.searchParams.set('revision', revision);
if (screenshots) await mkdir(screenshots, {recursive:true});

async function exercise(type, name, mobile) {
  const viewport = mobile ? {width:390,height:844} : {width:1440,height:900};
  const browser = await type.launch();
  try {
    const page = await browser.newPage({
      viewport, hasTouch:mobile, isMobile:mobile, deviceScaleFactor:mobile ? 3 : 1
    });
    page.setDefaultTimeout(15000);
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    const find = selector => page.locator(selector);
    const use = async (selector, options) => {
      const item = find(selector);
      await item.evaluate(node => node.scrollIntoView({block:'center'}));
      if (mobile) await item.tap(options);
      else await item.click(options);
    };
    const wait = (selector, text) => page.waitForFunction(([selector,text]) => {
      const status = document.querySelector('#status');
      if (status?.classList.contains('error')) throw new Error(status.textContent);
      return document.querySelector(selector)?.textContent.includes(text);
    }, [selector,text]);
    const noOverflow = async () => {
      const layout = await page.evaluate(() => ({
        width:document.documentElement.scrollWidth,
        viewport:innerWidth, touch:navigator.maxTouchPoints > 0
      }));
      assert.equal(layout.viewport, viewport.width);
      assert.ok(layout.width <= layout.viewport, JSON.stringify(layout));
      assert.equal(layout.touch, mobile);
    };
    const response = await page.goto(url.href, {waitUntil:'domcontentloaded',timeout:30000});
    assert.ok(response.ok(), 'HTTP ' + response.status());
    if (revision) assert.equal(await find('meta[name=revision]').getAttribute('content'), revision);
    console.log(name, browser.version(), viewport, page.url());
    await wait('#status','Rendered');
    const image = find('#image');
    await image.evaluate(img => img.decode());
    await noOverflow();

    const code = find('#code');
    await code.fill('/box {\n0 0 5 5 rectfill\n} def');
    await use('#format');
    await find('#undoFormat').waitFor();
    assert.equal(await code.inputValue(), '/box {\n  0 0 5 5 rectfill\n} def');
    await code.fill('1 add');
    await use('#check');
    await wait('#problems .warning','underflow');
    await code.fill('/bad {');
    await use('#check');
    await wait('#problems .error','Unclosed');
    await use('#problems .error');
    assert.equal(await code.evaluate(input => input.selectionStart), 5);

    await find('#example').selectOption({label:'Stack lab'});
    await wait('#status','Rendered');
    await use('#trace');
    await use('#run');
    await wait('#drawingInfo','4 drawings');
    await image.evaluate(img => img.decode());
    const box = await image.boundingBox();
    assert.ok(box.width > 200 && box.height > 200);
    await use('#image', {position:{x:box.width / 3,y:2 * box.height / 3}});
    await wait('#drawingInfo','Occurrence 3');
    assert.equal(await find('#colors .painted').textContent(), 'rectfill');
    await find('#selection').evaluate(img => img.decode());
    assert.equal(await image.getAttribute('src'), await find('#save').getAttribute('href'));
    await noOverflow();
    if (screenshots) await page.screenshot({
      path:screenshots + '/' + name + '.jpg', type:'jpeg', quality:82, fullPage:true, scale:'css'
    });
    await use('#showSource');
    await page.waitForFunction(() => {
      const token = document.querySelector('#colors .painted').getBoundingClientRect();
      const editor = document.querySelector('#code').getBoundingClientRect();
      return token.top >= Math.max(0,editor.top) && token.bottom <= Math.min(innerHeight,editor.bottom)
        && token.left >= editor.left && token.right <= editor.right;
    });
    assert.ok(await code.evaluate(input => input.selectionStart === input.value.indexOf('rectfill')));
    await use('#findDrawing');
    await wait('#drawingInfo','Showing all 4');
    await use('#clearDrawing');
    await use('#image', {position:{x:box.width / 3,y:2 * box.height / 3}});
    await wait('#drawingInfo','Occurrence 3');
    await use('#beforeDrawing');
    await wait('#position','Next rectfill');
    await wait('#drawingInfo','2 drawings');
    await noOverflow();
    await use('#step');
    await wait('#drawingInfo','3 drawings');
    assert.deepEqual(errors, []);
    console.log(name, 'passed: render, format, warning, error, pick #3, source visibility, reverse lookup, debug step, layout');
  } finally {
    await browser.close();
  }
}

const cases = [[chromium,'desktop',false],[chromium,'phone-chromium',true]];
if (process.argv.includes('--webkit')) cases.push([webkit,'phone-webkit',true]);
for (const args of cases) {
  try {
    await exercise(...args);
  } catch (error) {
    console.error(args[1], error);
    process.exitCode = 1;
  }
}
