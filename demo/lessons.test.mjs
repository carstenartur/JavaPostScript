import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {lessons} from './site/lessons.js';
import {linkFor,linkedProgram} from './site/links.js';

const graphics = ['box1','fan','box2','fancolor','box4','arcs','fanclip'];
const values = {stack:260, assignment:42, double:42, if:7, ifelse:7, absolute:7,
  repeat:65536, loop:0, for:15, inch:108};
const course = 'https://www.cs.odu.edu/~zeil/cs390/f26A/Public/turing-complete/';

function download(file,limit) {
  try {
    return execFileSync('curl',['-fsSL','--proto','=https','--max-time','12',
      '--max-filesize',String(limit),course+file],{encoding:'latin1',timeout:15000});
  } catch { return ''; }
}

// Only the optional integration check contacts ODU. No downloads go into the site.
async function originals(page) {
  const cases = [];
  let listings;
  for (const id of graphics) {
    const file = id+'.ps';
    let raw = download(file,8192), origin = 'file';
    if (!raw.trimStart().startsWith('%!')) {
      listings ??= await page.evaluate(html=>{
        const template = document.createElement('template');
        template.innerHTML = html;
        return [...template.content.querySelectorAll('pre')].map(p=>p.textContent)
          .filter(text=>text.trimStart().startsWith('%!'));
      }, download('index.html',500000));
      raw = listings.length === graphics.length && listings[graphics.indexOf(id)];
      origin = 'inline listing';
    }
    assert.ok(raw,'Missing CS390 source for '+file);
    cases.push([file,raw,origin]);
  }
  return cases;
}

async function ink(page) {
  return page.locator('#image').evaluate(async img=>{
    await img.decode();
    const canvas = document.createElement('canvas');
    canvas.width = img.naturalWidth;
    canvas.height = img.naturalHeight;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(img,0,0);
    const {data} = ctx.getImageData(0,0,canvas.width,canvas.height);
    for (let i=0;i<data.length;i+=4)
      if (data[i+3] && data[i]+data[i+1]+data[i+2]<740) return true;
    return false;
  });
}

async function open(page,url,raw,engine) {
  await page.goto(url);
  await page.waitForFunction(source=>document.querySelector('#code')?.value===source &&
    document.querySelector('#fileNote').textContent.includes('review before running') &&
    document.querySelector('#status').textContent.startsWith('Ready'),raw.replace(/\r\n?/g,'\n'));
  await page.selectOption('#engine',engine);
  assert.ok(await page.isChecked('#debug'));
  assert.equal(await page.textContent('#position'),'');
  assert.ok(await page.locator('#image').isHidden());
  assert.match(await page.textContent('#status'),/^Ready/);
}

async function run(page,expectedError) {
  await page.click('#run');
  await page.waitForFunction(()=>{
    const status = document.querySelector('#status');
    return status.classList.contains('error') || status.textContent.startsWith('Rendered') ||
      document.querySelector('#position').textContent.includes('Finished');
  },null,{timeout:10000});
  const message = await page.textContent('#status');
  if (expectedError) assert.match(message,expectedError);
  else assert.match(message,/^(Debug preview|Rendered)/);
}

export async function testLessons(browser,base) {
  for (const hash of ['#debug=%zz','#debug=%00','#debug=','#lesson=unknown','#debug='+'a'.repeat(8192)])
    assert.throws(()=>linkedProgram(hash));
  assert.throws(()=>linkFor(base,' '.repeat(4000)+'1'));
  const custom = '% 100% + &# ä\r\n2 3 add';
  const url = linkFor(base+'?remove#old',custom);
  assert.equal(new URL(url).search,'');
  assert.equal(linkedProgram(new URL(url).hash).raw,custom);

  const page = await browser.newPage({viewport:{width:390,height:844}});
  const sources = process.env.COURSE_TEST==='true' ? await originals(page) : [];
  console.log('CS390 external programs loaded',sources.length);
  for (const engine of ['js','wasm']) {
    for (const [id,raw] of lessons) {
      const href = base+'#lesson='+id;
      assert.equal(linkFor(base,raw),href);
      await open(page,href,raw,engine);
      if (id==='stack') {
        await page.click('#share');
        assert.equal(await page.inputValue('#linkText'),href);
        await page.click('#step');
        await page.waitForFunction(()=>document.querySelector('#position').textContent.includes('Step'));
      }
      await run(page);
      if (graphics.includes(id)) assert.ok(await ink(page),id);
      else assert.equal(Number(await page.locator('#stack li').first().textContent()),values[id],id);
    }
    console.log('CS390 lessons passed',engine,lessons.size);
    for (const [raw,error] of [
      ['10 x 1 add mul',/undefined/i],
      ['/double { 2 * } def 3 double',/undefined/i],
      ['16 { 2 mul } repeats',/undefined/i],
      ['{ 1 sub dup 0 le { exit } if } loop',/stackunderflow/i],
      ['1 atan',/stackunderflow/i]
    ]) {
      await open(page,linkFor(base,raw),raw,engine);
      await run(page,error);
    }
    console.log('CS390 expected errors passed',engine);
    for (const [file,raw,origin] of sources) {
      await page.setInputFiles('#file',{name:file,mimeType:'application/postscript',buffer:Buffer.from(raw,'latin1')});
      await page.waitForFunction(name=>document.querySelector('#fileNote').textContent.startsWith(name),file);
      await page.click('#share');
      const href = await page.inputValue('#linkText');
      assert.equal(linkedProgram(new URL(href).hash).raw,raw);
      await open(page,href,raw,engine);
      await run(page);
      assert.ok(await ink(page),file+' debug');
      await page.uncheck('#debug');
      await run(page);
      assert.ok(await ink(page),file+' render');
      console.log('CS390',file,origin,engine,'debug and render passed');
    }
  }
  await open(page,url,custom,'js');
  await page.click('#share');
  assert.equal(await page.inputValue('#linkText'),url);
  await page.goto(base+'#debug=%zz');
  await page.getByText(/Cannot open debugger link/).waitFor();
  assert.equal(await page.inputValue('#code'),'');
  await page.close();
}
