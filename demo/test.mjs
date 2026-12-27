import { chromium } from '../browser/node_modules/playwright/index.mjs';
import assert from 'node:assert/strict';
const browser = await chromium.launch({args: ['--disable-gpu'], executablePath: process.env.CHROMIUM_EXECUTABLE});
try {
  const page = await browser.newPage();
  page.on('pageerror', e => console.error(e.message));
  await page.goto(process.argv[2]);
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
    await page.click('#back');
    await waitFor('Next mul');
    await page.click('#play');
    await waitFor('Next def');
    await page.click('#play');
    await page.click('#run');
    await waitFor('Finished');
    assert.deepEqual(await page.locator('#stack li').allTextContents(), ['72.0']);
    assert.match(await page.locator('#bindings').innerText(), /side = 144/);
    await page.locator('img').evaluate(img => img.decode());
    console.log('Debug replay passed', engine);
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
} finally {
  await browser.close();
}
