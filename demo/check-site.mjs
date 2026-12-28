// Exercise the real published page in a fresh context. No intercepted requests.
import assert from 'node:assert/strict';
import {mkdir,readFile} from 'node:fs/promises';
import {chromium, webkit} from '../browser/node_modules/playwright/index.mjs';

const manifest = JSON.parse(await readFile(new URL('./package.json',import.meta.url),'utf8'));
const expected = manifest.dependencies['@carstenhammer/java-postscript'];
const cliArgs = process.argv.slice(2);
const webkitOnly = cliArgs.includes('--webkit-only');
const [base, revision, screenshots] = cliArgs.filter(arg => arg !== '--webkit' && arg !== '--webkit-only');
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
        viewport:innerWidth
      }));
      assert.equal(layout.viewport, viewport.width);
      assert.ok(layout.width <= layout.viewport, JSON.stringify(layout));
    };
    const response = await page.goto(url.href, {waitUntil:'domcontentloaded',timeout:30000});
    assert.ok(response.ok(), 'HTTP ' + response.status());
    if (revision) assert.equal(await find('meta[name=revision]').getAttribute('content'), revision);
    console.log(name, browser.version(), viewport, page.url());
    await wait('#status','Rendered');
    await wait('#version','npm '+expected+' ·');
    console.log(name, 'verified npm', expected);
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
    await page.waitForFunction(() => document.querySelector('#code').selectionStart === 5);

    await find('#example').selectOption({label:'Stack lab'});
    await wait('#status','Rendered');
    await use('#trace');
    await use('#run');
    await wait('#drawingInfo','4 drawings');
    await image.evaluate(img => img.decode());
    // A capabilities counter cannot prove which input reached the drawing.
    // Listen on the actual target and require a browser-generated event.
    const inputEvents = await image.evaluateHandle(node => {
      const events = [];
      node.addEventListener('touchstart', event => {
        if (event.isTrusted && event.touches.length) events.push('touchstart');
      }, {passive:true, once:true});
      node.addEventListener('pointerdown', event => {
        if (event.isTrusted) events.push('pointerdown:' + event.pointerType);
      }, {passive:true, once:true});
      return events;
    });
    const box = await image.boundingBox();
    assert.ok(box.width > 200 && box.height > 200);
    await use('#image', {position:{x:box.width / 3,y:2 * box.height / 3}});
    await wait('#drawingInfo','Occurrence 3');
    const events = await inputEvents.jsonValue();
    await inputEvents.dispose();
    const points = await page.evaluate(() => navigator.maxTouchPoints);
    console.log(name, 'maxTouchPoints', points, 'preview input', events);
    if (mobile) assert.ok(events.includes('touchstart') || events.includes('pointerdown:touch'),
      'The drawing received no trusted touch input');
    else assert.ok(events.includes('pointerdown:mouse'), 'The drawing received no mouse input');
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
    const lesson = new URL(url);
    lesson.searchParams.set('exercise','stack');
    lesson.hash = 'lesson=stack';
    await page.goto(lesson.href,{waitUntil:'domcontentloaded'});
    await wait('#status','Ready.');
    assert.ok(await find('#debug').isChecked());
    assert.equal(await find('#position').textContent(),'');
    await use('#run');
    await wait('#position','Finished');
    assert.deepEqual(await page.locator('#stack li').allTextContents(),['260']);
    console.log(name, 'shared debugger exercise passed');
    assert.deepEqual(errors, []);
    console.log(name, 'passed: render, format, warning, error, pick #3, source visibility, reverse lookup, debug step, layout');
  } finally {
    await browser.close();
  }
}

const cases = webkitOnly ? [] : [[chromium,'desktop',false],[chromium,'phone-chromium',true]];
if (webkitOnly || cliArgs.includes('--webkit')) cases.push([webkit,'phone-webkit',true]);
for (const args of cases) {
  try {
    await exercise(...args);
  } catch (error) {
    console.error(args[1], error);
    process.exitCode = 1;
  }
}
