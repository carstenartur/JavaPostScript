// SPDX-License-Identifier: MIT
import assert from 'node:assert/strict';

export async function testPrinter(browser,url,engine) {
  const page=await browser.newPage();
  const status=async text=>{
    await page.waitForFunction(text=>{
      const output=document.querySelector('#status');
      if(output.classList.contains('error')) throw Error(output.textContent);
      return output.textContent.startsWith('Debug preview') &&
        document.querySelector('#position').textContent.includes(text);
    },text,{timeout:20000});
  };
  const bindings=()=>page.innerText('#bindings');
  try {
    await page.goto(url);
    await page.selectOption('#engine',engine);
    await page.selectOption('#example',{label:'Printer clock'});
    await page.click('#printerSettings summary');
    await page.fill('#printerOffset','60');
    await page.fill('#printerTime','2026-12-31T23:15:09');
    await page.check('#debug');
    await status('Step 0 ');
    await page.click('#debugWatch summary');
    await page.selectOption('#watchAccess','WRITE');
    await page.fill('#watchKey','second');
    await page.click('#continue');
    await status('write second');
    assert.match(await bindings(),/second = 9/);
    await page.click('#run');
    await status('Finished');
    assert.match(await bindings(),/year = 2027/);
    assert.match(await bindings(),/weekday = 5/);
    for(const label of ['Printer configuration','Interpreter diagnostics']){
      await page.selectOption('#example',{label});
      await status('Step 0 ');
      await page.click('#run');
      await status('Finished');
      await page.locator('#image').evaluate(image=>image.decode());
    }
    const source='/device (%JavaPostScript%) currentdevparams def /job device /JobCount get def '+
      '/runtime device /Runtime get def 1 2 add';
    await page.fill('#code',source);
    await page.click('#first');
    await status('Step 0 ');
    await page.click('#step');
    await status('Step 1 ');
    await page.click('#run');
    await status('Finished');
    assert.match(await bindings(),/job = 1/);
    assert.ok((await bindings()).includes(engine==='js'?'(JavaScript)':'(WebAssembly)'));
    await page.click('#first');
    await status('Step 0 ');
    assert.equal(await page.inputValue('#code'),source);
    await page.click('#run');
    await status('Finished');
    assert.match(await bindings(),/job = 2/);
  } finally {
    await page.close();
  }
}
