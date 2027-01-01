import assert from 'node:assert/strict';
import { once } from 'node:events';
import { readFile } from 'node:fs/promises';
import { createServer } from 'node:http';
import { createRequire } from 'node:module';
import { testPreview } from '../examples/eps/browser.mjs';
import panel from './panel.cjs';
import nativeHelp from './media/operator-hover.cjs';

const {operatorInfo}=nativeHelp;

const { chromium } = createRequire(new URL('../browser/package.json', import.meta.url))('playwright');
const editorText='% 🟢\r\n/longname { dup } def\r\nlongname';
assert.equal(operatorInfo(editorText,editorText.lastIndexOf('longname')).definition,editorText.indexOf('/longname'));
assert.equal(operatorInfo('(rectfill)',2),undefined);
const template = await readFile(new URL('./media/index.html', import.meta.url), 'utf8');
const types = {js: 'text/javascript', mjs: 'text/javascript', json: 'application/json',
  css: 'text/css', wasm: 'application/wasm'};
const server = createServer(async (req, res) => {
  const send = (type, body) => res.writeHead(200, {'Content-Type': type}).end(body);
  try {
    const path = new URL(req.url, origin).pathname;
    if (path === '/favicon.ico') return res.writeHead(204).end();
    if (path === '/') return send('text/html', panel.html(template, origin + '/media/', origin));
    if (path === '/preview') return send('text/html', '<!doctype html><title>EPS preview</title><img>');
    const match = /^\/(?:media|browser|examples\/eps)\/(?:[\w-]+\/)*[\w.-]+\.(js|mjs|json|css|wasm)$/.exec(path);
    if (!match) return res.writeHead(404).end();
    const base = path.startsWith('/media/') ? '.' : '..';
    send(types[match[1]], await readFile(new URL(base + path, import.meta.url)));
  } catch (error) {
    console.error(error);
    res.writeHead(500).end();
  }
});

async function testPanel(page, origin) {
  const raw = ['%!PS-Adobe-3.0 EPSF-3.0', '%%BoundingBox: 0 0 120 80', '% café',
    '3 3 8 8 rectfill', 'gsave', '1 0 0 setrgbcolor', '14 17 95 50 rectfill', 'grestore'].join('\r\n');
  await page.addInitScript(() => {
    window.sent = [];
    window.acquireVsCodeApi = () => ({postMessage: message => window.sent.push(message)});
  });
  await page.goto(origin);
  await page.waitForFunction(() => window.sent.some(message => message.type === 'ready'));
  await page.evaluate(raw => window.postMessage({type: 'source', name: 'sample.eps', raw}, '*'), raw);
  await page.waitForFunction(text => document.querySelector('#code').value === text, raw.replaceAll('\r\n', '\n'));
  for (const id of ['debug', 'trace', 'profile']) assert.ok(await page.isChecked('#' + id), id);
  const image = page.locator('#image');
  assert.equal(await image.isVisible(), false);
  assert.equal(await page.textContent('#position'), '');
  assert.match(await page.textContent('#status'), /^Ready/);

  const editor=page.locator('#code');
  await editor.focus();
  await editor.evaluate(input=>input.setSelectionRange(input.value.indexOf('rectfill'),input.value.indexOf('rectfill')));
  await editor.press('Shift+F1');
  const card=page.locator('#operatorCard');
  assert.match(await card.textContent(),/^rectfill.*Level 2/);
  assert.equal(await card.locator('a[href*=".java#"]').count(),0);
  await page.check('#javaDetails');
  assert.match(await card.innerText(),/paintRectangles/);
  const links=await card.locator('a').evaluateAll(anchors=>anchors.map(a=>a.href));
  assert.equal(links.length,4);
  for (const link of links)
    assert.match(link,/^https:\/\/(?:github\.com\/carstenartur\/JavaPostScript\/blob\/[0-9a-f]{40}\/|www\.adobe\.com\/jp\/print\/postscript\/pdfs\/PLRM\.pdf#page=\d+$)/);
  const hover=await page.locator('#colors span',{hasText:'setrgbcolor'}).boundingBox();
  await page.mouse.move(hover.x+hover.width/2,hover.y+hover.height/2);
  await page.waitForFunction(()=>document.querySelector('#operatorCard b')?.textContent==='setrgbcolor');
  await page.click('#operatorHelp summary');

  async function waitForStep(label) {
    await page.waitForFunction(text => {
      const status = document.querySelector('#status');
      if (status.classList.contains('error')) throw new Error(status.textContent);
      return document.querySelector('#position').textContent.includes(text);
    }, label);
  }
  async function expectReveal(control, offset) {
    await page.evaluate(() => { window.sent.length = 0; });
    await control.click();
    await page.waitForFunction(() => window.sent.some(message => message.type === 'reveal'));
    const target = await page.evaluate(() => window.sent.find(message => message.type === 'reveal'));
    assert.equal(target.offset, offset);
  }

  await page.click('#run');
  await waitForStep('Finished');
  assert.match(await page.textContent('#profileReport'), /Complete.*2 drawings/);
  assert.match(await page.innerText('#profileMemory'), /Peak VM/);
  assert.ok(await page.locator('#profileLines tbody tr').count() > 0);
  await image.evaluate(img => img.decode());

  // The center hits the second rectfill. The host needs raw offsets including every CR.
  await expectReveal(image, raw.lastIndexOf('rectfill'));
  assert.equal(await page.textContent('#colors .painted'), 'rectfill');
  await page.click('#beforeDrawing');
  await waitForStep('Next rectfill');
  await expectReveal(page.locator('#step'), raw.indexOf('grestore'));
  await waitForStep('Next grestore');
  assert.equal(await page.textContent('#colors .current'), 'grestore');
  // A local edit invalidates offsets into the VS Code document.
  await page.fill('#code', '42 pop');
  await page.evaluate(() => { window.sent.length = 0; });
  await page.click('#step');
  await waitForStep('Step 0 ');
  assert.equal(await page.evaluate(() => window.sent.some(message => message.type === 'reveal')), false);
  console.log('VS Code webview profiling, drawing selection and stepping passed.');
}

server.listen(0, '127.0.0.1');
await once(server, 'listening');
const origin = 'http://127.0.0.1:' + server.address().port;
let browser;
try {
  browser = await chromium.launch({executablePath: process.env.CHROMIUM_EXECUTABLE || undefined});
  for (const test of [testPanel, testPreview]) {
    const page = await browser.newPage();
    page.setDefaultTimeout(15000);
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    page.on('console', message => { if (message.type() === 'error') console.error(message.text()); });
    await test(page, origin);
    assert.deepEqual(errors, []);
    await page.close();
  }
} finally {
  await browser?.close();
  server.close();
}
