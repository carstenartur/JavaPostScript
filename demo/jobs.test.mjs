import './outline.test.mjs';
import assert from 'node:assert/strict';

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
  await wait('Page 1');
  await page.locator('#search').fill('shadow');
  await page.getByRole('button',{name:/Shadow study/}).click();
  await wait('Page 2');
  await page.locator('#scan').click();
  await wait('Scan complete');
  assert.equal(await page.locator('#distribution').textContent(),'1 color · 1 gray · 1 blank');
  assert.match(await page.locator('#plates').textContent(),/Cyan/);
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
  await upload('showpage unknownPostScriptToken');
  await wait('Ready');
  await page.locator('#scan').click();
  await page.locator('#jobStatus.error').waitFor();
  assert.ok(await page.locator('#report').isHidden());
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
