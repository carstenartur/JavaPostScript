// Run with node demo/language.test.mjs. The same ES module serves the browser
// without requiring a "type": "module" change to the demo package.
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
const js = await readFile(new URL('./site/language.js', import.meta.url), 'utf8');
const {lex, analyze, format, indentation} = await import('data:text/javascript,' + encodeURIComponent(js));

const names = new Set(['bind', 'def', 'mul', 'dup', 'add', 'stroke', 'moveto', 'show']);
const check = text => analyze(text, names);
const pieces = text => Array.from(lex(text, names), t => [t.kind, text.slice(t.start, t.end)]);
const significant = text => pieces(text).filter(([kind]) => kind);

const raw = '%!PS-Adobe-3.0\r\n% café\r/x{//moveto (a\\(b\\) (c) % }) <F> <~z~> 16#FA .5 1E+3 dup}bind def';
assert.equal(pieces(raw).map(([, word]) => word).join(''), raw);
assert.deepEqual(significant(raw).map(([kind]) => kind), ['comment', 'comment', 'name',
  'bracket', 'name', 'string', 'string', 'string', 'number', 'number', 'number',
  'operator', 'bracket', 'operator', 'operator']);
assert.deepEqual(check(raw), []);
assert.deepEqual(check('/strok {dup mul} bind def 3 strok'), []);
assert.deepEqual(check('userProcedure add'), []); // Dynamic stack effects.
assert.deepEqual(check('{} 1 (currentfile) % currentfile\n'), []);
assert.deepEqual(check('0 0 moveto stroke'), []);
assert.match(check('1 add')[0].message, /underflow/);
assert.match(check('storke')[0].message, /stroke/);
assert.equal(check('[ 12 >>')[0].severity, 'warning');
assert.equal(check('mark 1 ]')[0].severity, 'warning');
const bad = '% café\r\n} <ag> { (unfinished';
assert.deepEqual(check(bad).map(t => [t.severity, bad.slice(t.start, t.end)]),
  [['error', '}'], ['error', '<ag>'], ['error', '{'], ['error', '(unfinished']]);
for (const input of ['<AE', '<~!', '<~!~>', '<~!z~>', '<~uuuuu~>', ')', '>', '(unfinished\\']) {
  assert.equal(check(input)[0].severity, 'error');
  assert.throws(() => format(input));
}
assert.ok(check('}'.repeat(10000)).length <= 100);

for (const eol of ['\n', '\r', '\r\n']) {
  const block = ['%!PS-Adobe-3.0', ' /box {', '%%Page: 1 1', ' (one', '   two ) show',
    '<a', '  b>', ' [', '1 <<', '/k 3', '>>', '  ]', '\t} bind def'].join(eol);
  const formatted = format(block);
  assert.equal(formatted, ['%!PS-Adobe-3.0', '/box {', '%%Page: 1 1', '  (one', '   two ) show',
    '  <a', '  b>', '  [', '    1 <<', '      /k 3', '    >>', '  ]', '} bind def'].join(eol));
  assert.deepEqual(significant(formatted), significant(block));
  assert.equal(format(formatted), formatted);
  const long = '% header' + eol + '/large {' + '1 2 add '.repeat(11) + '} def';
  assert.ok(format(long).includes('{' + eol + '  1 2 add'));
  assert.equal(format(format(long)), format(long));
  assert.deepEqual(significant(format(long)), significant(long));
}
assert.equal(format('/x {dup mul} def'), '/x { dup mul } def');
const selected = '  {\r\n1\r\n2\r\n   }';
assert.equal(format(selected, {start: 5, end: 8, indent: 4}), '  {\r\n    1\r\n2\r\n   }');
assert.equal(format(selected, {start: 5, end: 5}), selected);
assert.equal(indentation('{', 1), '  ');
assert.equal(indentation('{[1 2]}', 5, 4), '        ');
assert.equal(indentation('{(text)}', 3), null);
assert.equal(indentation('(<%) % {\n', 9), '');
assert.throws(() => format('{'));
assert.throws(() => format('[ >>'));
assert.throws(() => format('1', {indent: 0}));
assert.throws(() => format('1', {start: 2}));
assert.throws(() => format('{'.repeat(129) + '}'.repeat(129)));
assert.throws(() => format('{\n' + '1\n'.repeat(70000) + '}'), /limit/);

for (const marker of ['currentfile', '/currentfile', '//currentfile', 'eexec', 'StartData', 'setobjectformat',
  '(currentfile) cvx exec', '%%BeginBinary: 3', '%%BeginData: 3', '%%BeginDocument: x.eps',
  '%%BeginPreview: 0 0 1 1', '\x80abc', '\x00']) {
  const unsafe = '{\n' + marker + '\n}((';
  assert.equal(check(unsafe)[0].severity, 'info');
  assert.throws(() => format(unsafe), /byte-sensitive/);
  assert.equal(indentation(unsafe, 1), null);
}
console.log('Editor language checks passed.');
