import assert from 'node:assert/strict';
import {markDifferences, sampleSize, sameBounds, summarize} from './site/comparison.js';

const page = {x:-10, y:0, width:20000, height:10000};
assert.deepEqual(sampleSize(page),[512,256]);
assert.deepEqual(sampleSize({...page,width:0.01}),[1,512]);
assert.ok(sameBounds(page,{...page}));
assert.ok(!sameBounds(page,{...page,x:0}));
assert.ok(!sameBounds(page,{...page,height:100}));

const a = new Uint8ClampedArray([255,255,255,255, 0,0,0,255, 0,0,0,255]);
const b = a.slice();
const out = new Uint8ClampedArray(a.length);
assert.equal(markDifferences(a,b,out),0);
b[6] = 1;
assert.equal(markDifferences(a,b,out),1);
assert.deepEqual([...out],[255,255,255,255, 192,39,24,255, 204,204,204,255]);
assert.equal(a[6],0);
assert.equal(b[6],1);

const font = {kind:'Font',name:'Fixed',resolved:'Courier',offset:0,count:2};
const report = {work:42,resources:[font,{...font,offset:12},{...font,resolved:'Fixed',count:1}]};
const summary = summarize({viewport:page,step:15,report});
assert.equal(summary.metrics.Steps,15);
assert.equal(summary.metrics['Work units'],42);
assert.equal(summary.metrics['Distinct resources'],2);
assert.equal(summary.metrics['Resource operations'],5);
assert.deepEqual([...summary.uses.values()],[4,1]);
