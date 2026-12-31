// Loaded only by the preview test, alongside the playground's own workers.
// The debug loader selects this build. Normal playback uses the released npm package.
import {load} from './debug-engine.js';

self.onmessage=async ({data:{jobs,graphics}})=>{
  try {
    const mark='initgraphics newpath 2 3 moveto 9 3 lineto 9 7 lineto closepath fill';
    const check='\ncount 1 eq { true eq } { clear false } ifelse { '+mark+' } if';
    let count=0;
    const images=[];
    for(const name of ['js','wasm']) {
      const engine=await load(name);
      const render=(ps,level)=>engine.renderSvgAtLevel(ps,200000,0,0,20,20,'',0,'',false,level);
      const expected=render(mark,1);
      if(!expected.includes('<path ') || render('false'+check,1)===expected) throw Error(name+' marker control');
      for(const {id,level,source} of jobs) {
        try {
          const actual=id.startsWith('fileops.')
            ? engine.renderSvgWithScratch(source+check,200000,0,0,20,20,level)
            : render(source+check,level);
          if(actual!==expected) throw Error('unexpected stack or output');
        } catch(error) {
          throw Error(name+' Level '+level+' '+id+' failed: '+error);
        }
        count++;
      }
      for(const {id,level,source,samples} of graphics) {
        const label=name+' Level '+level+' '+id;
        try { images.push({label,samples,svg:render(source,level)}); }
        catch(error) { throw Error(label+' failed: '+error); }
      }
    }
    self.postMessage({count,images});
  } catch(error) {
    self.postMessage({error:String(error)});
  }
};
