import './outline.test.mjs';
import assert from 'node:assert/strict';

import {jobNavigator} from './site/job-navigation.js';
import {previewPixels} from './site/preview-pixels.js';
import {pageCache} from './site/page-cache.js';

{
  const cache = pageCache(12);
  const image = bytes => ({data:new Uint8ClampedArray(bytes)});
  cache.put(1,image(8),{number:1});
  cache.put(2,image(4));
  assert.equal(cache.get(1).analysis.number,1);
  cache.put(3,image(4));
  assert.equal(cache.get(2),undefined);
  assert.ok(cache.get(1));
  cache.put(3,image(8));
  assert.equal(cache.get(1),undefined);
  cache.put(4,image(16));
  assert.ok(!cache.get(4) && cache.get(3));
}

{
  const log = [];
  const go = jobNavigator({
    canAdvanceRasterJob:() => true,
    pinRasterPage:limit => { log.push('pin'+limit); return true; },
    trySelectRasterPage:n => { log.push(n); return n === 21 ? 3 : 1; }
  });
  const remember = n => log.push('save'+n);
  for (const n of [1,2,20,3,2,22,4]) assert.ok(go(n,remember));
  assert.deepEqual(log,[1,2,19,'save19',20,'pin1000000',3,2,21,'save21',22,'pin1000000',4]);
  log.length = 0;
  const copies = jobNavigator({
    canAdvanceRasterJob:() => false,
    trySelectRasterPage:n => { log.push(n); return 0; }
  });
  for (const n of [1,100,200]) assert.ok(copies(n,remember));
  assert.deepEqual(log,[1,100,200]);
}

{
  function send(put) {
    put(0,8,0xff332211,2,3,4,5,6,7,8);
    put(8,1,0xff5588aa);
    return '{"page":1}';
  }
  const combined = previewPixels({previewWithAnalysis:send},3,3,true);
  assert.deepEqual(combined.analysis,{page:1});
  assert.deepEqual([...combined.pixels.slice(0,4)],[17,34,51,255]);
  assert.deepEqual([...combined.pixels.slice(-4)],[170,136,85,255]);
  const plain = previewPixels({copyRasterBand:(w,h,y,n,put) => send(put)},3,3,false);
  assert.deepEqual(plain.pixels,combined.pixels);
  assert.throws(() => previewPixels({previewWithAnalysis:send},4,3,true),/Incomplete/);
}

export async function testJobs(page, base) {
  await page.setViewportSize({width:1280,height:900});
  await page.goto(base);
  await page.getByRole('link', {name:'Print jobs'}).click();
  const wait = async text => {
    await page.waitForFunction(text => {
      const field = document.getElementById('jobStatus');
      if (field.classList.contains('error')) throw new Error(field.textContent);
      return field.textContent.includes(text);
    }, text, {timeout:20000});
  };
  const upload = value => page.locator('#jobFile').setInputFiles({
    name:'sample.ps',mimeType:'application/postscript',buffer:Buffer.from(value, 'latin1')
  });
  const pixel = () => page.locator('#paper').evaluate(canvas =>
    [...canvas.getContext('2d').getImageData(25,canvas.height-25,1,1).data]);
  // Hold only the real scanner's final reply. This lets the test exercise
  // races with user input and termination without relying on scan speed.
  async function holdScan() {
    await page.evaluate(() => {
      const post = Worker.prototype.postMessage;
      Worker.prototype.postMessage = function(...args) {
        if (args[0].scan) {
          Worker.prototype.postMessage = post;
          const receive = this.onmessage;
          this.onmessage = event => {
            if (event.data.complete === undefined) return receive(event);
            window.deliverScan = () => {
              delete window.deliverScan;
              receive(event);
            };
          };
        }
        return post.apply(this,args);
      };
    });
    await page.locator('#scan').click();
    await page.waitForFunction(() => !!window.deliverScan);
  }
  await wait('Page 1');
  await page.locator('#search').fill('shadow');
  await page.getByRole('button',{name:/Shadow study/}).click();
  await wait('Page 2');
  await page.locator('#scan').click();
  await wait('Scan complete');
  assert.equal(await page.locator('#distribution').textContent(),'1 color · 1 gray · 1 blank');
  assert.match(await page.locator('#plates').textContent(),/Cyan/);
  // A browser without Wasm GC must still scan the same job. Only engine
  // initialization may fall back, before any PostScript has run.
  const wasm = '**/engine/debug/postscript.wasm';
  let blocked = 0;
  await page.route(wasm,route => { blocked++; return route.abort(); });
  try {
    await page.locator('#scan').click();
    await wait('Scan complete');
    assert.equal(blocked,1);
    assert.equal(await page.locator('#distribution').textContent(),'1 color · 1 gray · 1 blank');
  } finally {
    await page.unroute(wasm);
  }
  await page.getByText('Estimate cost').click();
  await page.locator('#mono').fill('0.02');
  await page.locator('#color').fill('0.10');
  await page.locator('#sets').fill('3');
  assert.match(await page.locator('#estimate').textContent(),/0.36.*0.12/);
  // Half a cent at the invoice boundary. Binary floating point undershoots.
  await page.locator('#sets').fill('1');
  await page.locator('#mono').fill('0.003');
  await page.locator('#color').fill('0.022');
  assert.equal(await page.locator('#estimate').textContent(),'€0.03 · All gray €0.01');
  await page.locator('#sets').fill('1.5');
  assert.ok(!(await page.locator('#estimate').textContent()).includes('€'));
  await page.locator('#sets').fill('1');
  await page.locator('#search').fill('');
  await page.locator('#category').selectOption('BLANK');
  assert.equal(await page.locator('#contents button').count(),1);
  await page.locator('#contents button').click();
  await wait('Page 3');
  assert.match(await page.locator('#issues').innerText(),/No marks/);
  await upload('%!PS-Adobe-3.0\r\n%%Pages: 2\r\n%%Page: one 1\r\nshowpage\r\n' +
    '%%Page: two 2\r\n%%BeginDocument: local.eps\r\n%%Page: inner 1\r\n' +
    '%%EndDocument\r\n0 0 90 90 rectfill showpage\r\n%%Trailer');
  await wait('Ready');
  await page.locator('#technical summary').click();
  await page.getByRole('button',{name:/Document · local.eps/}).click();
  await page.waitForFunction(() => document.getElementById('excerpt').textContent.startsWith('%%BeginDocument: local.eps'));
  const jump = page.locator('#sections button[data-page]');
  assert.ok(await jump.isDisabled());
  await page.locator('#preview').click();
  await wait('Page 1');
  await jump.click();
  await wait('Page 2');
  assert.deepEqual(await pixel(),[0,0,0,255]);
  await upload('/box { 0 0 90 90 rectfill } def\r\n1 0 0 setrgbcolor box showpage\r\n' +
    '0 0 1 setrgbcolor box showpage\n' + '%'.padEnd(300000,'-'));
  await wait('Ready');
  assert.ok(await page.locator('#report').isHidden());
  assert.equal(await page.locator('#search').inputValue(), '');
  assert.equal(await page.locator('#excerpt').textContent(), '');
  assert.ok(await page.locator('#paper').isHidden());
  await page.locator('#preview').click();
  await wait('Page 1');
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await page.locator('#comparison summary').click();
  await page.locator('#second').setInputFiles({
    name:'empty.ps', mimeType:'application/postscript', buffer:Buffer.from('showpage')
  });
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await page.locator('#compare').click();
  await wait('8100 changed pixels');
  assert.deepEqual(await pixel(),[241,0,110,255]);
  await page.locator('#original').click();
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await page.locator('#next').click();
  await wait('Page 2');
  await page.locator('#compare').click();
  await page.locator('#jobStatus.error').waitFor();
  assert.match(await page.locator('#jobStatus').textContent(),/second file/);
  await page.locator('#remove').click();
  assert.deepEqual(await pixel(),[0,0,255,255]);
  await page.locator('#next').click();
  await wait('No page 3');
  assert.equal(await page.locator('#number').getAttribute('max'),'2');
  assert.deepEqual(await pixel(),[0,0,255,255]);
  await page.locator('#number').fill('1');
  await page.locator('#number').press('Enter');
  await wait('Page 1');
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await wait('Cached');
  await page.locator('#next').click();
  await wait('Page 2');
  await wait('Cached');
  assert.deepEqual(await pixel(),[0,0,255,255]);
  await holdScan();
  assert.ok(await page.locator('#scanStatus').isVisible());
  const diagonal = '0.25 21.75 moveto 523.7 811.35 lineto 90.3 728.2 lineto closepath fill showpage\n' +
    'showpage\n'.repeat(8);
  await upload(diagonal);
  await wait('Ready');
  await page.evaluate(() => window.deliverScan());
  assert.ok(await page.locator('#scanStatus').isHidden());
  assert.ok(await page.locator('#report').isHidden());
  assert.equal(await page.locator('#contents button').count(),0);
  await page.locator('#preview').click();
  await wait('Page 1');
  await page.locator('#second').setInputFiles({
    name:'same.ps', mimeType:'application/postscript', buffer:Buffer.from(diagonal)
  });
  async function identical() {
    assert.equal(await page.locator('#paper').evaluate(canvas =>
      canvas.getContext('2d').getImageData(250,96,1,1).data[0]),0);
    await page.locator('#compare').click();
    await wait('changed pixels');
    assert.equal(await page.locator('#mode').textContent(),'Page 1 · 0 changed pixels');
    await page.locator('#original').click();
  }
  await identical();
  await holdScan();
  const numberField = page.locator('#number');
  await numberField.fill('2');
  await page.locator('#contents button').first().focus();
  await page.evaluate(() => window.deliverScan());
  await wait('Scan complete');
  assert.equal(await numberField.inputValue(),'2');
  assert.ok(await page.locator('#contents button').first().evaluate(b => b === document.activeElement));
  await numberField.focus();
  await page.waitForFunction(() => document.querySelectorAll('#contents button').length === 9);
  // Evict the combined preview and compare again using the post-scan path.
  await numberField.press('Enter');
  await wait('Page 2');
  for (let i=3; i<=9; i++) {
    await page.locator('#next').click();
    await wait('Page ' + i);
  }
  await numberField.fill('1');
  await numberField.press('Enter');
  await wait('Page 1');
  assert.ok(!(await page.locator('#jobStatus').innerText()).includes('Cached'));
  await identical();
  await upload('1 0 0 setrgbcolor 0 0 60 60 rectfill 0 setgray 10 10 30 30 rectfill showpage');
  await wait('Ready');
  await page.locator('#preview').click();
  await wait('Page 1');
  assert.deepEqual(await pixel(),[0,0,0,255]);
  await page.locator('#issues button').first().click();
  await wait('Paint 1 alone');
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await page.locator('#original').click();
  assert.deepEqual(await pixel(),[0,0,0,255]);
  await page.setViewportSize({width:375,height:812});
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  await upload('%%Pages: 1\n%%Page: Only 1\n2 { showpage } repeat');
  await wait('Ready');
  await page.locator('#scan').click();
  await wait('Page 1');
  assert.match(await page.locator('#confidence').textContent(),/differs/);
  assert.equal(await page.locator('#total').textContent(),'/ 2');
  await upload('/#copies 2 def 0 0 90 90 rectfill showpage /#copies 1 def showpage');
  await wait('Ready');
  assert.equal(await page.locator('#number').getAttribute('max'),'10000');
  await page.locator('#scan').click();
  await wait('Page 1');
  assert.equal(await page.locator('#distribution').textContent(),'0 color · 2 gray · 1 blank');
  await page.locator('#mono').fill('0.075');
  await page.locator('#sets').fill('3');
  assert.equal(await page.locator('#estimate').textContent(),'€0.45 · All gray €0.45');
  for (const [number,shade] of [[3,255],[2,0],[1,0]]) {
    await page.locator('#number').fill(String(number));
    await page.locator('#number').press('Enter');
    await wait('Page ' + number);
    assert.deepEqual(await pixel(),[shade,shade,shade,255]);
  }
  await upload(Array.from({length:12},(_,i) =>
    (i===10 ? '1 0 0' : '0 0 1')+' setrgbcolor 0 0 90 90 rectfill showpage').join('\n'));
  await wait('Ready');
  await page.locator('#preview').click();
  await wait('Page 1');
  await page.locator('#number').fill('12');
  await page.locator('#number').press('Enter');
  await wait('Page 12');
  assert.deepEqual(await pixel(),[0,0,255,255]);
  await page.locator('#previous').click();
  await wait('Page 11');
  await wait('Cached');
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await page.locator('#previous').click();
  await wait('Page 10');
  assert.deepEqual(await pixel(),[0,0,255,255]);
  await page.locator('#settings summary').click();
  await page.locator('#format').selectOption('A3');
  await wait('Ready');
  await page.locator('#preview').click();
  await wait('842 × 1191');
  assert.equal(await page.locator('#paper').getAttribute('height'),'1191');
  assert.ok(!(await page.locator('#jobStatus').innerText()).includes('Cached'));
  await page.locator('#format').selectOption('A4');
  await wait('Ready');
  // Use one engine throughout a preview, including on browsers
  // where startup has to fall back. The second page needs the first's VM.
  const hashes = [];
  const extendedJob = '/box { 0 0 90 90 rectfill } def box showpage\n' +
    '1 0 0 setrgbcolor box showpage\nunknownPostScriptToken';
  for (const fallback of [false,true]) {
    const loads = [];
    let blockWasm = fallback;
    const modules = '**/engine/debug/postscript.*';
    await page.route(modules,route => {
      const name = route.request().url().split('/').pop();
      loads.push(name);
      return blockWasm && name === 'postscript.wasm' ? route.abort() : route.continue();
    });
    try {
      await upload(extendedJob);
      await wait('Ready');
      if (!fallback) {
        await page.locator('#trusted').check();
        await wait('Ready');
      }
      assert.deepEqual(loads,[]);
      await page.locator('#preview').click();
      await wait('Page 1');
      assert.deepEqual(await pixel(),[0,0,0,255]);
      await page.locator('#next').click();
      await wait('Page 2');
      assert.deepEqual(await pixel(),[255,0,0,255]);
      hashes.push(await page.locator('#paper').evaluate(async canvas => {
        const rgba = canvas.getContext('2d').getImageData(0,0,canvas.width,canvas.height).data;
        return [...new Uint8Array(await crypto.subtle.digest('SHA-256',rgba))];
      }));
      // An execution error must not trigger another engine or replay.
      await page.locator('#next').click();
      await page.locator('#jobStatus.error').waitFor();
      assert.deepEqual(loads,fallback ? ['postscript.wasm','postscript.js'] : ['postscript.wasm']);
      // Changing module availability must never mix engines in a comparison.
      blockWasm = !fallback;
      loads.length = 0;
      await page.locator('#second').setInputFiles({
        name:'same.ps', mimeType:'application/postscript', buffer:Buffer.from(extendedJob)
      });
      await page.locator('#compare').click();
      if (fallback) {
        await wait('0 changed pixels');
        assert.equal(await page.locator('#mode').textContent(),'Page 2 · 0 changed pixels');
        assert.deepEqual(loads,['postscript.js']);
      } else {
        await page.locator('#jobStatus.error').filter({hasText:'Cannot reload WebAssembly'}).waitFor();
        assert.deepEqual(loads,['postscript.wasm']);
      }
    } finally {
      await page.unroute(modules);
    }
  }
  assert.deepEqual(hashes[0],hashes[1]);
  await page.locator('#settings summary').click();
  // Keep the scanner busy while selecting a page on the independent cursor.
  await upload('1 0 0 setrgbcolor 0 0 90 90 rectfill showpage 2000 { 0 0 90 90 rectfill showpage } repeat');
  await wait('Ready');
  await page.locator('#scan').click();
  await page.locator('#scanStatus').filter({hasText:'Provisional'}).waitFor();
  await page.locator('#tree').evaluate(t=>t.open=true);
  assert.ok(await page.locator('#preview').isEnabled());
  assert.ok(await page.locator('#report').isHidden());
  assert.ok(await page.locator('#category').isVisible());
  await page.locator('#preview').click();
  await wait('Page 1');
  assert.deepEqual(await pixel(),[255,0,0,255]);
  assert.ok(await page.locator('#scanStatus').isVisible());
  await page.locator('#stop').click();
  await wait('Stopped');
  assert.ok(await page.locator('#scanStatus').isHidden());
  assert.ok(await page.locator('#report').isHidden());
  assert.ok(await page.locator('#category').isHidden());
  assert.ok(await page.locator('#scan').isEnabled());
  assert.deepEqual(await pixel(),[255,0,0,255]);
  await upload('showpage unknownPostScriptToken');
  await wait('Ready');
  await page.locator('#scan').click();
  await page.locator('#jobStatus.error').waitFor();
  assert.ok(await page.locator('#report').isHidden());
  assert.equal(await page.locator('#scanStatus').textContent(),'');
  assert.ok(await page.locator('#category').isHidden());
  assert.equal(await page.locator('#contents button').count(),0);
  assert.ok(await page.locator('#preview').isEnabled());
  assert.equal(await page.locator('#estimate').textContent(),'');
  await upload('{} loop');
  await wait('Ready');
  await page.locator('#preview').click();
  await page.locator('#stop').click();
  await wait('Stopped');
  await page.locator('#exampleJob').click();
  await wait('Page 1');
  console.log('Print jobs passed');
}
