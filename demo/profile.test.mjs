import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';

// A fresh context per target also exercises lazy loading and mobile layout.
export async function testProfile(browser,url,engine) {
  const mobile = engine === 'wasm';
  const page = await browser.newPage({viewport: mobile ? {width:390,height:844} : {width:1440,height:900},
    isMobile:mobile, hasTouch:mobile});
  page.setDefaultTimeout(12000);
  const errors = [], requests = [];
  page.on('pageerror', e => errors.push(e.message));
  page.on('request', r => requests.push(r.url()));
  const get = id => page.locator('#' + id);
  const press = async id => mobile ? get(id).tap() : get(id).click();
  async function wait(id, text) {
    await page.waitForFunction(([id,text]) => {
      const status = document.getElementById('status');
      if (status.classList.contains('error')) throw new Error(status.textContent);
      return document.getElementById(id)?.textContent.includes(text);
    },[id,text]);
  }
  async function download() {
    const [file] = await Promise.all([page.waitForEvent('download'),press('profileExport')]);
    assert.equal(file.suggestedFilename(),'postscript-profile.json');
    return JSON.parse(await readFile(await file.path(),'utf8'));
  }
  try {
    await page.goto(url);
    await wait('status','Rendered');
    if (mobile) {
      await get('engine').selectOption(engine);
      await wait('status','Rendered');
    }
    assert.ok(!requests.some(r => /\/(profile-tools|comparison|graphics-state|debug-worker)\.js/.test(r)));
    await press('profile');
    await press('trace');
    await get('example').selectOption({label:'Profile lab'});
    await wait('status','Profiled');
    await wait('drawingInfo','4 drawings');
    await wait('profileResources','Times-Roman');
    assert.match(await get('profileResources').innerText(),/GaramondNo8-Reg/);
    assert.equal(await get('graphicsState').locator('clipPath').count(),1);
    assert.match(await get('graphicsState').innerText(),/CTM/);
    assert.ok(await get('pinBaseline').isEnabled());
    const snapshot = await download();
    assert.equal(snapshot.complete,true);
    assert.equal(snapshot.engine,engine);
    assert.ok(!('source' in snapshot) && !('svg' in snapshot));
    const {report} = snapshot;
    assert.equal(report.peakVm,8032);
    assert.equal(report.drawings,4);
    assert.equal(report.lines.reduce((a,b) => a+b.hits,0),snapshot.step);
    assert.equal(report.lines.reduce((a,b) => a+b.work,0),report.work);
    assert.equal(report.resources[0].line,5);
    assert.equal(report.resources[0].resolved,'Times-Roman');
    assert.ok(report.svgBytes > 0);
    await press('profilePeak');
    const selected = () => get('code').evaluate(c => c.value.slice(c.selectionStart,c.selectionEnd));
    assert.equal(await selected(),'array');
    await page.locator('#profileResources tbody button').first().click();
    assert.equal(await selected(),'selectfont');

    const program = await get('code').inputValue();
    await press('pinBaseline');
    await get('code').fill(program.replace('4 setlinewidth','12 setlinewidth'));
    assert.equal(await get('profileReport').isVisible(),false);
    await press('run');
    await wait('status','Profiled');
    await page.waitForSelector('#differenceCount[data-changed]');
    assert.ok(Number(await get('differenceCount').getAttribute('data-changed')) > 0);
    assert.match(await get('comparisonMetrics').innerText(),/Peak VM/);
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    await get('code').fill(program);
    await press('run');
    await wait('status','Profiled');
    await page.waitForSelector('#differenceCount[data-changed="0"]');
    await press('discardBaseline');
    assert.equal(await get('differencePreview').count(),0);
    await press('debug');
    await wait('position','Step 0 ');
    assert.ok(await get('pinBaseline').isDisabled());
    await get('trigger').selectOption('VM');
    await press('continue');
    await wait('position','VM reached 8032');
    assert.equal(await page.locator('#colors .current').textContent(),'pop');
    await get('trigger').selectOption('OPERATOR');
    await get('argument').fill('rectstroke');
    await press('continue');
    await wait('position','Before rectstroke');
    assert.ok(await get('findDrawing').isDisabled());
    assert.equal((await download()).report.drawings,0);
    await get('trigger').selectOption('DRAWINGS');
    await get('argument').fill('2');
    await press('continue');
    await wait('position','Page reached 2 drawings');
    await wait('drawingInfo','2 drawings');
    assert.equal((await download()).complete,false);
    await get('code').fill('/side 7 def side');
    await get('trigger').selectOption('VARIABLE');
    await press('continue');
    await wait('position','/side changed');
    assert.equal(await page.locator('#colors .current').textContent(),'side');
    await press('run');
    await wait('position','Finished');
    await press('debug');
    await wait('status','Profiled');
    await press('trace');
    await get('code').fill('/Fixed findfont pop');
    await press('run');
    await wait('status','Profiled');
    await wait('profileResources','Courier');
    await press('profile');
    assert.equal(await get('profileArea').isVisible(),false);
    await get('code').fill('3 4 add');
    await press('run');
    await wait('status','Rendered');
    assert.deepEqual(errors,[]);
    console.log('Profile, export, resources, graphics, conditional stops and comparison passed',engine);
  } finally {
    await page.close();
  }
}
