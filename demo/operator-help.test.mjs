// SPDX-License-Identifier: MIT
// Tests the build-time join without writing generated resources to the checkout.
import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {readFile,mkdtemp,writeFile,rm,cp} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {fileURLToPath,pathToFileURL} from 'node:url';

const root=fileURLToPath(new URL('../',import.meta.url));
const dir=await mkdtemp(join(tmpdir(),'jps-help-'));
try {
  const catalog=execFileSync('python3',['scripts/operator_catalog.py'],{cwd:root,encoding:'utf8'});
  await writeFile(join(dir,'package.json'),'{"type":"module"}');
  await writeFile(join(dir,'catalog.js'),catalog);
  for (const file of ['language','operator-glossary'])
    await cp(join(root,'demo/site/'+file+'.js'),join(dir,file+'.js'));
  const info=await readFile(join(root,'demo/site/operator-info.js'),'utf8');
  await writeFile(join(dir,'info.js'),info.replace('./engine/operator-catalog.js','./catalog.js'));
  const {revision,entries}=await import(pathToFileURL(join(dir,'catalog.js')));
  const {operatorInfo,levelHints}=await import(pathToFileURL(join(dir,'info.js')));
  const {gloss}=await import(pathToFileURL(join(dir,'operator-glossary.js')));
  const pinned='https://github.com/carstenartur/JavaPostScript/blob/'+revision+'/';
  assert.match(revision,/^[0-9a-f]{40}$/);
  assert.match(catalog,/Adobe Systems Incorporated/);
  assert.equal(entries.filter(x=>x.level).length,382);
  const documents=new Map();
  async function line(path,index) {
    if (!documents.has(path)) documents.set(path,(await readFile(join(root,path),'utf8')).split('\n'));
    const result=documents.get(path)[index-1];
    assert.ok(result?.trim(),path+'#L'+index);
    return result;
  }
  for(const entry of entries) {
    const [file,index]=entry.java;
    await line('src/main/java/io/github/carstenartur/postscript/'+file+'.java',index);
    if (!entry.level) continue;
    const [test,kind,row]=entry.test;
    assert.equal((await line('src/browser/test/'+kind+'.tsv',row)).split('\t')[0],test);
    assert.ok(entry.page>=524 && entry.page<=723);
    assert.ok(entry.review.endsWith('.md'));
    await line('conformance/'+entry.review,1);
  }
  const described=entries.filter(x=>gloss(x.name));
  assert.equal(described.length,entries.length);
  assert.equal(operatorInfo('12 12 exch',7).effect,'a b → b a');
  assert.equal(operatorInfo('12 12 exch',10).effect,'a b → b a');
  const exch=operatorInfo('exch',0);
  assert.ok(exch.references[0].java.href.startsWith(pinned));
  assert.match(exch.references[0].java.href,/OperandStack.java#L\d+$/);
  assert.equal(exch.references[0].links[0].href.split('#')[1],'page=595');
  for (const [word,owner] of [['moveto','PathOperators'],['save','VmOperators'],['show','TextOperators'],
    ['shfill','PatternOperators'],['setrgbcolor','ColorOperators'],['filter','StreamOperators']]) {
    const href=operatorInfo(word,0).references[0].java.href;
    const lineNumber=Number(href.split('#L')[1]);
    assert.ok(href.endsWith('/'+owner+'.java#L'+lineNumber));
    const branch=await line('src/main/java/io/github/carstenartur/postscript/'+owner+'.java',lineNumber);
    assert.ok(branch.includes(word.toUpperCase()));
  }
  assert.equal(operatorInfo('StartData',0).references.length,2);
  assert.match(operatorInfo('StartData',0).references[1].java.href,/FontSetLoader/);
  assert.equal(operatorInfo('toString',0),undefined);
  assert.equal(operatorInfo('constructor',0),undefined);
  const shadow='/rectfill {pop pop pop pop} bind def 1 2 3 4 rectfill', at=shadow.lastIndexOf('rectfill');
  assert.deepEqual(levelHints(shadow,1),[]);
  assert.equal(operatorInfo(shadow,at,1).definition,0);
  const resolved=binding=>operatorInfo(shadow,at,2,{name:'rectfill',offset:at,binding,definition:0});
  assert.equal(resolved('userdict').references.length,0);
  assert.equal(resolved('bound').references.length,1);
  assert.match(resolved('undefined').origin,/Undefined/);
  const outer='/x 1 def 1 dict begin /x 2 def x end x';
  assert.equal(operatorInfo(outer,outer.indexOf('x end')).definition,outer.indexOf('/x 2'));
  assert.equal(operatorInfo(outer,outer.length-1).definition,0);
  for (const alias of ['/shfill /fill load def shfill','/shfill /literal def shfill','/shfill //fill def shfill']) {
    assert.equal(operatorInfo(alias,alias.lastIndexOf('shfill')).definition,0);
    assert.deepEqual(levelHints(alias,2),[]);
  }
  assert.equal(levelHints('/shfill 1 2 def shfill',2).length,1);
  assert.equal(levelHints('1 dict begin /rectfill {pop} def rectfill end rectfill',1).length,1);
  assert.deepEqual(levelHints('rectfill shfill',0),[]);
  assert.deepEqual(levelHints('rectfill shfill',3),[]);
  assert.equal(levelHints('rectfill shfill',2).length,1);
  assert.equal(levelHints('rectfill shfill',1).length,2);
  assert.equal(levelHints('<< /Key 12 >> //name <~z~>',1).length,4);
  assert.equal(levelHints('shfill '.repeat(300),1).length,100);
  assert.equal(levelHints('setshared',1).length,1);
  assert.match(levelHints('setoverprintmode',3)[0].message,/extension/);
  for (const s of ['(shfill)','% shfill','/shfill where {shfill} if','/rectfill known','currentfile shfill',
    '%%BeginBinary: 10\nshfill','(dyn) cvx exec shfill','eexec shfill','<736866696c6c>']) {
    assert.deepEqual(levelHints(s,1),[],s);
    assert.equal(operatorInfo(s,s.indexOf('shfill')),undefined,s);
  }
  const raw='(a) % comment\r\n1 2 3 4 rectfill';
  assert.equal(levelHints(raw,1)[0].start,raw.indexOf('rectfill'));
  console.log('Operator catalog verified',entries.length,'bindings,',described.length,'representative stack effects.');
} finally { await rm(dir,{recursive:true,force:true}); }
