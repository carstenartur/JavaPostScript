import {build} from 'esbuild';
import {cp,mkdir,readdir,rm} from 'node:fs/promises';
import {fileURLToPath} from 'node:url';

process.chdir(fileURLToPath(new URL('.',import.meta.url)));
const demo = '../demo/site';
await rm('media',{force:true,recursive:true});
await mkdir('media/engine/debug',{recursive:true});
for (const name of await readdir(demo)) {
  if (/\.(?:html|css|js)$/.test(name) && !['platform.js','debug-engine.js'].includes(name))
    await cp(demo+'/'+name,'media/'+name);
}
for (const name of ['platform.js','debug-engine.js']) await cp(name,'media/'+name);
await cp('../LICENSE','LICENSE');
await cp('../LICENSE','media/engine/LICENSE');
for (const name of ['licenses','THIRD_PARTY_NOTICES.md'])
  await cp('../browser/'+name,'media/engine/'+name,{recursive:true});
await cp('../browser/eps.js','media/engine/debug/eps.js');
await cp('../browser/dist/postscript.js','media/engine/debug/postscript.js');
for (const name of ['operators.js','operator-catalog.js','printer-examples.js'])
  await cp(demo+'/engine/'+name,'media/engine/'+name);
// The desktop extension loads this pure lookup separately from the webview.
await build({entryPoints:['media/operator-info.js'],bundle:true,format:'cjs',platform:'node',
  target:'node18',outfile:'media/operator-hover.cjs'});

const workers = {
  debug:'media/debug-worker.js',
  analysis:'media/analysis-worker.js',
  render:'render-worker.mjs'
};
for (const [name,entry] of Object.entries(workers)) {
  const result = await build({entryPoints:[entry],bundle:true,format:'esm',platform:'browser',
    target:'es2022',outfile:'media/'+name+'.bundle.js',external:['node:fs/promises'],metafile:true});
  if (Object.values(result.metafile.outputs).some(output=>output.imports.length))
    throw Error('Worker must be self-contained: '+name);
}
