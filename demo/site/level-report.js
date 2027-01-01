// SPDX-License-Identifier: MIT
import {createWorker} from './platform.js';

// Execution is always explicit. Use a disposable worker per profile so a timeout,
// live drawing selection or a previous execution cannot affect the next profile.
export function levelReport({host,button,source,engine,reveal}) {
  let generation=0, cancel;
  function clear(){
    generation++;
    cancel?.();
    cancel=undefined;
    host.replaceChildren();
    host.hidden=true;
    button.textContent='Run Levels 1–3';
  }
  function probe(raw,level){
    return new Promise(resolve=>{
      const task=createWorker('./debug-worker.js');
      const finish=result=>{
        clearTimeout(timer);
        task.terminate();
        cancel=undefined;
        resolve(result);
      };
      const timer=setTimeout(()=>finish({error:'Time limit reached'}),5000);
      cancel=()=>finish({error:'Cancelled'});
      task.onerror=()=>finish({error:'Worker unavailable'});
      task.onmessage=({data})=>finish(data);
      task.postMessage({engine:engine.value,probe:true,source:raw,level});
    });
  }
  button.onclick=async()=>{
    if(cancel){clear();return;}
    clear();
    const id=generation;
    const raw=source().raw;
    if(!raw.trim())return;
    host.hidden=false;
    button.textContent='Cancel level check';
    const note=document.createElement('p');
    note.textContent='Executing trusted input in three fresh VMs. Results apply only to the paths taken.';
    host.append(note);
    for(const level of [1,2,3]){
      const row=document.createElement('div');
      row.textContent='Level '+level+' · Running…';
      host.append(row);
      const {result:r,error}=await probe(raw,level).catch(e=>({error:e.message}));
      if(id!==generation)return;
      row.textContent='Level '+level+' · ';
      if(!r || r.failure){
        const issue=document.createElement('button');
        issue.type='button';
        issue.className='error';
        issue.textContent=error || r.failure;
        issue.disabled=!(r?.offset>=0);
        issue.onclick=()=>reveal(r.offset);
        row.append(issue);
      }else{
        row.append('Completed · '+r.step+' steps · '+r.operands+' operands · '+r.drawings+' marks on preview page');
      }
    }
    button.textContent='Run Levels 1–3';
  };
  return {clear};
}
