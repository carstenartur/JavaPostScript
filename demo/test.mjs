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
    for (const label of ['Orbit', 'Signal', 'Steps']) {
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
} finally {
  await browser.close();
}
