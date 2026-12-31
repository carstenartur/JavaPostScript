import {readFile} from 'node:fs/promises';
import assert from 'node:assert/strict';

async function table(path, header) {
  const lines=(await readFile(new URL(path,import.meta.url),'utf8')).trimEnd().split(/\r?\n/);
  assert.equal(lines.shift(),header);
  assert.ok(lines.length>0);
  return lines.map(line=>{
    const row=line.split('\t');
    assert.equal(row.length,4,line);
    return row;
  });
}

// Keep long lookup jobs in small batches to identify a missing name quickly.
async function inventory() {
  const rows=await table('../../../docs/language-levels.tsv','name\tlevel\tscope\tbinding');
  const tests=[];
  for(const level of [1,2,3]) {
    const lookups=[];
    for(const [name,minimum,scope,binding] of rows) {
      if(scope.startsWith('ProcSet.')) {
        const owner=scope.slice('ProcSet.'.length);
        if(level===3 && binding!=='gap') {
          lookups.push('/'+owner+' /ProcSet findresource /'+name+' get xcheck');
        }
        lookups.push('systemdict /'+name+' known not');
      } else {
        const visible=minimum!=='-' && Number(minimum)<=level;
        lookups.push('('+name+') cvn where {pop true} {false} ifelse'+(visible?'':' not'));
      }
    }
    for(let i=0;i<lookups.length;i+=20) {
      const prefix=level===1?'':'0 1 defineuserobject ';
      tests.push({id:'inventory.'+i,level,source:prefix+'true '+lookups.slice(i,i+20).join(' and ')+' and'});
    }
  }
  return tests;
}

export async function testConformance(page) {
  const rows=await table('./programs.tsv','id\tlevels\tkind\tprogram');
  const tests=rows.flatMap(([id,levels,kind,source])=>{
    assert.ok(['positive','negative'].includes(kind),id);
    return levels.split(',').map(level=>({id,level:Number(level),source}));
  });
  const batches=await inventory();
  const graphics=(await table('./graphics.tsv','id\tlevels\tsamples\tprogram'))
    .flatMap(([id,levels,samples,source])=>levels.split(',').map(level=>({id,level:Number(level),source,samples})));
  // Playwright serves just this test worker. Both generated products, the
  // loader and the page's security policy come from the preview unchanged.
  const url=new URL('./conformance-worker.mjs',page.url()).href;
  const body=await readFile(new URL('./conformance-worker.mjs',import.meta.url),'utf8');
  await page.route(url,route=>route.fulfill({contentType:'text/javascript',body}));
  let result;
  try {
    result=await page.evaluate(async ({url,jobs,graphics})=>{
      const worker=new Worker(url,{type:'module'});
      let timer;
      try {
        const {count,images}=await new Promise((resolve,reject)=>{
          timer=setTimeout(()=>reject(Error('Conformance worker timeout')),60000);
          worker.onerror=event=>reject(Error(event.message));
          worker.onmessage=({data})=>data.error?reject(Error(data.error)):resolve(data);
          worker.postMessage({jobs,graphics});
        });
        const canvas=document.createElement('canvas');
        canvas.width=canvas.height=20;
        const ctx=canvas.getContext('2d',{willReadFrequently:true});
        for(const {label,samples,svg} of images) {
          const image=new Image();
          image.src=URL.createObjectURL(new Blob([svg],{type:'image/svg+xml'}));
          try {
            await image.decode();
            ctx.clearRect(0,0,20,20);
            ctx.drawImage(image,0,0,20,20);
            for(const sample of samples.split(' ')) {
              const [x,y,argb]=sample.split(',');
              const [r,g,b,a]=ctx.getImageData(Number(x),Number(y),1,1).data;
              const actual=[a,r,g,b].map(v=>v.toString(16).padStart(2,'0')).join('');
              if(actual!==argb) throw Error(label+' at '+x+','+y+' expected '+argb+' got '+actual);
            }
          } finally { URL.revokeObjectURL(image.src); }
        }
        if(images.length!==graphics.length*2) throw Error('Missing graphics results');
        return count;
      } finally {
        clearTimeout(timer);
        worker.terminate();
      }
    },{url,jobs:tests.concat(batches),graphics});
  } finally { await page.unroute(url); }
  assert.equal(result,2*(tests.length+batches.length));
  console.log('JS and Wasm GC each passed',tests.length,'program/level pairs and',batches.length,'lookup batches and',graphics.length,'renderings');
}
