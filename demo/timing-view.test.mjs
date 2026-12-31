import assert from 'node:assert/strict';
import {timings} from './site/timing-view.js';
import {flamePaths} from './site/profile-charts.js';
import {lineChanges} from './site/comparison.js';

const rows=[1,4,2,5,3].map((n,i)=>({number:i+1,interpretationNanos:n,rasterNanos:n*10,text:'private'}));
const stats=timings(rows);
assert.equal(stats.p50,33);
assert.equal(stats.p95,55);
assert.equal(stats.raster,150);
assert.equal(stats.interpretation,15);
assert.ok(!('text' in stats.values[0]));
const report={procedures:[{name:'a',offset:7},{name:'b',offset:18}],
  paths:[[-1,-1,1,1],[0,0,3,7],[1,1,2,9],[0,1,4,5]]};
assert.deepEqual(flamePaths(report).map(p=>[p.start,p.total,p.depth]),
  [[0,10,0],[0,5,1],[0,2,2],[5,4,1]]);
assert.equal(flamePaths(report,true)[0].total,22);
assert.deepEqual(lineChanges(new Map([[1,10],[2,5]]),new Map([[1,12],[3,7]])),
  [{number:3,delta:7},{number:2,delta:-5},{number:1,delta:2}]);

export async function testTimings(page) {
  const host=page.locator('#timingView');
  await host.evaluate(el=>el.open=true);
  await page.locator('#timingSort').selectOption('number');
  const rows=page.locator('#timingRows button');
  await rows.first().waitFor();
  assert.equal(await rows.count(),4);
  await host.getByRole('button',{name:'Pin scan'}).click();
  await page.locator('#timingSort').selectOption('change');
  assert.match(await host.innerText(),/4 pinned pages/);
  await host.getByRole('button',{name:'Discard scan'}).click();
  await host.evaluate(el=>el.open=false);
}
