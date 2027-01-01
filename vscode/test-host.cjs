const assert = require('node:assert/strict');
const { test } = require('node:test');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { html, selection } = require('./panel.cjs');

test('webview limits scripts to installed resources and workers to blobs', () => {
  const template = readFileSync(join(__dirname, '../demo/site/index.html'), 'utf8');
  const root = 'https://extension.invalid/media/';
  const markup = html(template, root, 'https://extension.invalid');
  const policy = /http-equiv="Content-Security-Policy" content="([^"]+)"/.exec(markup)[1].split('; ');
  assert.ok(policy.includes("default-src 'none'"));
  assert.ok(policy.includes('script-src https://extension.invalid'));
  assert.ok(policy.includes('worker-src blob:'));
  assert.ok(markup.includes('src="' + root + 'app.js"'));
  for (const style of ['style','frame-history','operator-help','inspector'])
    assert.ok(markup.includes('href="' + root + style + '.css"'),style);
  assert.ok(!markup.includes('href="style.css"'));
});

test('raw UTF-16 offsets identify the exact occurrence, including the final token', () => {
  const raw = '% 🟢\r\n0 0 8 8 rectfill\r\n1 1 4 4 rectfill';
  const first = raw.indexOf('rectfill');
  const last = raw.lastIndexOf('rectfill');
  assert.deepEqual(selection(raw, first), [first, first + 'rectfill'.length]);
  assert.deepEqual(selection(raw, last), [last, raw.length]);
});

test('reject invalid reveal offsets and whitespace', () => {
  const raw = '1 2 add\r\n';
  for (const offset of [undefined, null, '0', NaN, -1, 0.5, 1, 7, 8, raw.length, Infinity]) {
    assert.equal(selection(raw, offset), undefined, String(offset));
  }
});
