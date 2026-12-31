import {resourceTools} from './resource-tools.js';

function element(tag,text) {
  const node=document.createElement(tag);
  if (text!==undefined) node.textContent=text;
  return node;
}

// A separate transparent layer keeps the cached image and comparison bytes intact.
export function textTools(host,show,paper) {
  const layer=element('canvas');
  layer.id='textHighlight';
  layer.hidden=true;
  layer.setAttribute('aria-hidden','true');
  paper.after(layer);
  const panel=element('details'), form=element('form');
  const mode=element('select'), query=element('input'), regex=element('input');
  mode.setAttribute('aria-label','Text search mode');
  for (const [value,label] of [['find','Full text'],['headings','Heading bookmarks'],['group','Group pages']]) {
    const option=element('option',label);
    option.value=value;
    mode.append(option);
  }
  query.type='search';
  query.id='findText';
  query.maxLength=160;
  query.placeholder='Printed text';
  query.setAttribute('aria-label','Printed text or expression');
  regex.type='checkbox';
  const label=element('label');
  label.append(regex,' Regular expression');
  const submit=element('button','Find text');
  const status=element('p'), list=element('div');
  status.setAttribute('role','status');
  list.className='textMatches';
  form.append(mode,query,label,submit);
  panel.append(element('summary','Text & bookmarks'),form,status,list);
  host.append(panel);
  const resources=resourceTools(host,show,element);
  let rows=[],active,timer,selected,busy=false,partial=false;
  function hide() { layer.hidden=true; }
  function display(number) {
    hide();
    if (selected?.number!==number || selected.start<0) return;
    const boxes=rows[number-1]?.textIndex?.boxes;
    if (!boxes?.length) return;
    layer.width=paper.width;
    layer.height=paper.height;
    const context=layer.getContext('2d');
    context.fillStyle='rgba(255,195,0,0.38)';
    context.strokeStyle='#b46100';
    for (const [from,to,x,y,right,bottom] of boxes) {
      if (from>=selected.end || to<=selected.start) continue;
      layer.hidden=false;
      context.fillRect(x-1,y-1,right-x+2,bottom-y+2);
      context.strokeRect(x-1,y-1,right-x+2,bottom-y+2);
    }
  }
  function stop() {
    active?.terminate();
    active=undefined;
    clearTimeout(timer);
  }
  function clear() {
    stop();
    selected=undefined;
    hide();
    list.replaceChildren();
  }
  function load(pages) {
    clear();
    rows=pages;
    resources.load(pages);
    const count=rows.filter(row=>row.textIndex?.text).length;
    partial=rows.some(row=>row.textIndex?.truncated);
    form.hidden=!count;
    status.textContent=rows.length
      ? count+' of '+rows.length+' pages have mapped text.'+(partial ? ' Index truncated.' : '')
      : 'Choose Scan job to search mapped text.';
  }
  function button(hit) {
    const entry=element('button','Page '+hit.number+' · ');
    entry.type='button';
    if (hit.start<0) entry.append(rows[hit.number-1].textIndex.heading);
    else {
      const text=rows[hit.number-1].textIndex.text;
      entry.append(text.slice(Math.max(0,hit.start-24),hit.start),
        element('mark',text.slice(hit.start,Math.min(hit.end,hit.start+96))),
        text.slice(hit.end,hit.end+24));
    }
    entry.disabled=busy;
    entry.onclick=()=>{
      if (busy) return;
      selected=hit;
      if (matchMedia('(max-width:720px)').matches) panel.open=false;
      show(hit.number);
    };
    return entry;
  }
  function results({hits,capped,error}) {
    if (error) {status.textContent=error;return;}
    status.textContent=hits.length+(capped ? '+' : '')+' results.'+(partial ? ' Index truncated.' : '');
    if (mode.value==='group') {
      const groups=new Map();
      for (const hit of hits) {
        const key=hit.label;
        if (!groups.has(key)) groups.set(key,[]);
        groups.get(key).push(hit);
      }
      for (const [key,items] of groups) {
        const group=element('details');
        group.append(element('summary',key+' ('+items.length+')'));
        group.ontoggle=()=>{
          if (group.open && group.children.length===1)
            for (const hit of items) group.append(button(hit));
        };
        list.append(group);
      }
    } else {
      let start=0;
      const more=element('button','More results');
      more.onclick=()=>{
        more.remove();
        for (const hit of hits.slice(start,start+50)) list.append(button(hit));
        start+=50;
        if (start<hits.length) list.append(more);
      };
      more.onclick();
    }
  }
  mode.onchange=()=>{
    load(rows);
    const group=mode.value==='group';
    query.placeholder=mode.value==='find' ? 'Printed text' : 'Optional pattern';
    submit.textContent=group ? 'Group pages' : mode.value==='find' ? 'Find text' : 'List bookmarks';
    if (group) status.textContent='Leave blank to group headings by number pattern, or use the first regex capture.';
    if (mode.value==='headings') status.textContent='Bookmarks use the first mapped line of each page.';
  };
  form.onsubmit=event=>{
    event.preventDefault();
    clear();
    status.textContent='Searching…';
    const worker=new Worker('./text-query.js',{type:'module'});
    active=worker;
    function finish(data) {
      if (active!==worker) return;
      stop();
      results(data);
    }
    worker.onmessage=event=>finish(event.data);
    worker.onerror=()=>finish({error:'Search failed.'});
    timer=setTimeout(()=>finish({error:'Search timed out. Use a simpler expression.'}),2500);
    const pages=rows.map(({number,textIndex})=>({number,text:textIndex?.text,
      heading:textIndex?.heading,group:textIndex?.group}));
    worker.postMessage({pages,mode:mode.value,query:query.value,regex:regex.checked});
  };
  function reset() {
    form.reset();
    panel.open=false;
    mode.onchange();
    load([]);
  }
  reset();
  return {reset,load,display,hide,busy(value) {
    busy=value;
    resources.busy(value);
    for (const entry of list.querySelectorAll('button')) entry.disabled=value;
  }};
}
