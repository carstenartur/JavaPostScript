// SPDX-License-Identifier: MIT
// Both stacks belong to one instruction in one replay. A previous pause may
// be from another execution, so its slot and object identities cannot be used.
const positive = n => Number.isSafeInteger(n) && n > 0;
const known = n => Number.isSafeInteger(n) && n >= 0;
const palette = id => positive(id) ? 'tone-' + (id % 5) : 'untracked';

export function movement({before,after}) {
  const edges = [];
  const sources = new Map();
  before.forEach(({id},index) => {
    if (positive(id)) sources.set(id,index);
  });
  after.forEach(({id,parents},to) => {
    if (!positive(id)) return;
    if (sources.has(id)) {
      // A surviving slot can have parents from a much earlier instruction.
      edges.push({from:sources.get(id),to,id,derived:false});
    } else {
      for (const parent of new Set(parents)) {
        if (sources.has(parent)) edges.push({from:sources.get(parent),to,id:parent,derived:true});
      }
    }
  });
  return edges;
}

function el(tag,css,text) {
  const node = document.createElement(tag);
  if (css) node.className = css;
  if (text != null) node.textContent = text;
  return node;
}

function svg(tag,attributes) {
  const node = document.createElementNS('http://www.w3.org/2000/svg',tag);
  for (const [key,value] of Object.entries(attributes)) node.setAttribute(key,value);
  return node;
}

// Keep each row at a fixed pitch and scroll both columns and the paths as
// one unit. Long values expand in the selection area, never over the arrows.
function wires(edges,rows) {
  const height = rows * 66;
  const paths = svg('svg',{viewBox:'0 0 100 '+height, preserveAspectRatio:'none',
    height, width:'100%', 'aria-hidden':'true'});
  for (const {from,to,id,derived} of edges) {
    const y = from * 66 + 29, z = to * 66 + 29;
    const d = 'M1 '+y+' C45 '+y+' 55 '+z+' 91 '+z;
    const line = svg('g',{class:palette(id)+(derived?' derived':from===to?' still':' moved')});
    line.append(svg('path',{d,class:'underlay'}),svg('path',{d,class:'link'}),
      svg('path',{d:'M87 '+(z-5)+' L99 '+z+' L87 '+(z+5)+' Z',class:'tip'}));
    if (from !== to && !derived) line.append(svg('path',{d,class:'motion',pathLength:100}));
    paths.append(line);
  }
  return paths;
}

function slotLabel(entry) {
  return positive(entry.id) ? 'S'+entry.id : '—';
}

function identity(entry) {
  const info = [];
  if (positive(entry.object)) info.push('Object #'+entry.object);
  if (positive(entry.storage)) {
    const view = known(entry.start) && known(entry.length) ?
      ' · start '+entry.start+' · length '+entry.length : '';
    info.push('Storage #'+entry.storage+view);
  }
  if (entry.parents?.length) info.push('From '+entry.parents.map(id=>'S'+id).join(', '));
  return info.join(' · ');
}

function operandFlow({trace,action,location,origin,pin,failed}) {
  const {before,after,beforeCount=before.length,afterCount=after.length} = trace;
  const edges = movement(trace), rows = Math.max(before.length,after.length,1);
  const panel = el('div','operand-flow'), labels = el('div','flow-labels');
  const label = (name,list,size) => name+' · '+(size > list.length ? list.length+' of ' : '')+size;
  labels.append(el('span',null,label('Before',before,beforeCount)),
    el('span',null,label(failed?'At error':'Now',after,afterCount)));
  const flow = el('div','flow-scroll'), selected = el('div','flow-detail');
  const legend = 'Top first. S identifies a slot. Solid paths follow it. Dashed paths link inputs to results. Select a value for its origin.';
  selected.setAttribute('aria-live','polite');
  const partial = trace.truncated || beforeCount>before.length || afterCount>after.length;
  selected.textContent = legend;
  function select(button,entry) {
    const reset = button.getAttribute('aria-pressed') === 'true';
    for (const peer of flow.querySelectorAll('button')) peer.setAttribute('aria-pressed','false');
    if (reset) {
      selected.textContent = legend;
      return;
    }
    button.setAttribute('aria-pressed','true');
    const text = el('div','slot-info');
    text.append(el('b',null,slotLabel(entry)+' · '+entry.type),el('code',null,entry.value));
    if (identity(entry)) text.append(el('div',null,identity(entry)));
    const links = el('div','step-actions');
    location(links,entry.offset);
    origin(links,entry.step);
    if (positive(entry.object)) pin(links,'#'+entry.object);
    if (positive(entry.storage) && entry.storage !== entry.object)
      pin(links,'#'+entry.storage,'Watch storage');
    selected.replaceChildren(text,links);
  }
  function column(slots,isBefore) {
    const side = el('div','slot-column');
    if (!slots.length) side.append(el('div','empty-stack','Empty'));
    slots.forEach((entry,index) => {
      const match = edges.find(edge=>!edge.derived && (isBefore?edge.from:edge.to) === index);
      const peer = match && (isBefore?match.to:match.from);
      const where = match && peer!==index ? (isBefore?'moves to ':'was at ')+peer : '';
      const button = action('',()=>select(button,entry),'flow-slot '+palette(entry.id));
      button.setAttribute('aria-pressed','false');
      button.title = [isBefore?'Before':'Current','position '+index,slotLabel(entry),entry.type,entry.value,
        identity(entry),where].filter(Boolean).join(' · ');
      button.setAttribute('aria-label',button.title);
      const value = el('span','slot-text');
      const object = positive(entry.object) ? '#'+entry.object+' ' : '';
      value.append(el('bdi',null,object+entry.value),el('small',null,entry.type));
      button.append(el('span','slot-ticket',slotLabel(entry)),value,el('small','slot-index',index));
      if (match && peer!==index) button.classList.add('relocated');
      side.append(button);
    });
    return side;
  }
  flow.append(column(before,true),wires(edges,rows),column(after,false));
  panel.append(labels,flow);
  if (partial) panel.append(el('p','step-warning','Partial trace. Only visible, tracked inputs are linked.'));
  panel.append(selected);
  return panel;
}

const kinds = {read:'Read',write:'Wrote',delete:'Deleted',enter:'Entered',leave:'Left',
  restore:'Restored',mutate:'Changed'};
const groups = [['memory','Memory'],['graphics','Graphics & color'],['fonts','Fonts'],
  ['input','Input'],['error','Error']];

// Compare the current, already formatted summaries. They can be shortened,
// restricted or ambiguous. Only the VM's binding reports an actual lookup.
export function matches(scopes,name) {
  const seen = new Map(), prefix = name+' = ', rows = [];
  for (let i=scopes.length-1; i>=Math.max(0,scopes.length-32); i--) {
    const scope = scopes[i];
    if (!seen.has(scope)) {
      const line = scope.entries.find(text=>text.startsWith(prefix));
      seen.set(scope,line?.slice(prefix.length) ?? (scope.entries[0]==='<restricted>' ? '<restricted>' : '—'));
    }
    rows.push({scope:scope.name+' ['+i+']',value:seen.get(scope)});
  }
  return rows;
}

function dictionaryMatches({trace,scopes,search,pin,isEnabled}) {
  const lookup = el('details','step-dictionaries');
  const title = el('summary',null,'Compare dictionary entries');
  const tools = el('div','step-actions'), field = el('input'), table = el('dl','step-facts');
  const hint = el('p',null,'Current stack, top first. Values are summaries.'+
    (scopes.length>32?' Showing 32 dictionaries.':''));
  field.type = 'search';
  field.placeholder = 'Name without /';
  field.maxLength = 128;
  field.disabled = !isEnabled();
  field.setAttribute('aria-label','Compare this name in current dictionaries');
  const last = trace.events?.findLast(e=>e.name && ['read','write','delete'].includes(e.kind));
  field.value = search.name || last?.name || trace.binding?.name || '';
  tools.append(field);
  lookup.append(title,tools,table,hint);
  function update() {
    const name=field.value;
    for (const button of tools.querySelectorAll('button')) button.remove();
    pin(tools,name);
    table.replaceChildren();
    if (!name) return;
    for (const row of matches(scopes,name)) table.append(el('dt',null,row.scope),el('dd',null,row.value));
  }
  field.oninput = () => {search.name=field.value; update();};
  lookup.ontoggle = () => {
    if (!lookup.isConnected) return;
    search.open=lookup.open;
    if (lookup.open) update();
  };
  lookup.open=search.open;
  return lookup;
}

function eventLog(context) {
  const {trace,location,pin,scopes} = context;
  const list = el('div','step-log');
  const binding = trace.binding;
  if (binding?.name) {
    const heading = el('div','step-actions');
    heading.append(el('b',null,binding.scope==='bound'?'Bound operator':'Next lookup'),el('bdi',null,binding.name));
    location(heading,binding.offset,'Definition');
    if (binding.scope!=='bound') pin(heading,binding.name);
    const result = el('div','step-result');
    result.append(el('bdi',null,binding.scope || 'No scope reported'),
      document.createTextNode(' → '),el('code',null,binding.value || '—'));
    list.append(heading,result);
  }
  if (scopes.length) list.append(dictionaryMatches(context));
  if (trace.eventsTruncated) list.append(el('p','step-warning','Only a portion of the event log is available.'));
  if (!trace.events?.length) list.append(el('p',null,'No recorded events.'));
  for (const event of [...(trace.events ?? [])].reverse()) {
    const item = el('div','step-event'), actions = el('div','step-actions');
    actions.append(el('b',null,kinds[event.kind] || event.kind));
    if (event.name) actions.append(el('bdi',null,(event.kind==='mutate'?'index ':'')+event.name));
    if (known(event.step)) actions.append(el('small',null,'Step '+event.step));
    location(actions,event.offset);
    if (event.name && ['read','write','delete'].includes(event.kind)) pin(actions,event.name);
    if (positive(event.object))
      pin(actions,'#'+event.object,event.kind==='mutate'?'Watch storage':'Watch');
    item.append(actions);
    const tag = event.kind==='mutate' ? 'Storage #' : 'Object #';
    const scope = [event.scope,positive(event.object) ? tag+event.object : ''].filter(Boolean).join(' · ');
    if (scope) item.append(el('div','event-scope',scope));
    if (event.before || event.after) {
      const delta = el('div','event-values');
      if (event.kind==='read') delta.append(el('code',null,event.after || event.before));
      else delta.append(el('code',null,event.before || '—'),document.createTextNode(' → '),
          el('code',null,event.after || '—'));
      item.append(delta);
    }
    list.append(item);
  }
  return list;
}

function facts(values) {
  const list = el('dl','step-facts');
  for (const [name,value] of Object.entries(values)) {
    list.append(el('dt',null,name),el('dd',null,value ?? '—'));
  }
  return list;
}

// Render on demand. Keep no history or VM references. Values and names from
// PostScript are plain text in both the web page and the VS Code webview.
export function createInspector({host,reveal,watch,seek}) {
  const details = el('details','step-details'), summary = el('summary');
  const heading = el('b',null,'Step details'), caption = el('span','step-caption');
  const reason = el('span','step-reason'), body = el('div','step-content');
  summary.append(heading,caption,reason);
  details.append(summary,body);
  host.replaceChildren(details);
  const search = {name:'',open:false};
  let live = true, current, page = 'events';

  function action(label,fn,css='') {
    const button = el('button',css,label);
    button.type = 'button';
    button.disabled = !live;
    button.onclick = fn;
    return button;
  }
  function location(parent,offset,label='Show') {
    if (!reveal || !known(offset) || offset >= current.program.raw.length) return;
    const {program} = current;
    const pos = program.toEditor(offset);
    const link = action(label+' L'+program.line(pos),()=>reveal(offset));
    link.title = 'Line '+program.line(pos)+' · column '+program.column(pos);
    parent.append(link);
  }
  function origin(parent,step) {
    if (seek && known(step)) parent.append(action('Replay step '+step,()=>seek(step)));
  }
  function pin(parent,name,label='Watch') {
    if (watch && name && name.length<=128 && !name.endsWith('…'))
      parent.append(action(label+' '+name,()=>watch(name)));
  }
  function render() {
    body.replaceChildren();
    if (!current || !details.open) return;
    const {trace,failed,failure,scopes} = current;
    const context = {trace,failed,action,location,pin,origin,scopes,search,isEnabled:()=>live};
    const left = el('div','step-left'), instruction = el('div','step-actions');
    instruction.append(el('b',null,failed?'Failed instruction':known(trace.step)?'Last instruction':'Initial state'),
      el('code',null,trace.op || '—'));
    location(instruction,trace.offset);
    origin(instruction,trace.step);
    left.append(instruction,operandFlow(context));
    const right = el('div','step-right'), nav = el('div','step-nav'), view = el('div','step-view');
    nav.setAttribute('role','group');
    nav.setAttribute('aria-label','Inspection views');
    const options = [['events','Names & changes',()=>eventLog(context)]];
    for (const [key,title] of groups) {
      let group = trace[key];
      if (key==='error' && !Object.keys(group ?? {}).length && failure) group = {Message:failure};
      if (Object.keys(group ?? {}).length) options.push([key,title,()=>facts(group)]);
    }
    function choose(key) {
      const selected = options.find(([id])=>id===key) ?? options[0];
      page = selected[0];
      for (const button of nav.children) button.setAttribute('aria-pressed',String(button.dataset.page === page));
      view.replaceChildren(selected[2]());
      view.scrollTop = 0;
    }
    for (const [key,title] of options) {
      const button = action(title,()=>choose(key));
      button.dataset.page = key;
      nav.append(button);
    }
    choose(page);
    right.append(nav,view);
    body.append(left,right);
  }

  function clear() {
    current = undefined;
    caption.textContent = reason.textContent = '';
    host.hidden = true;
    search.name = '';
    page = 'events';
    body.replaceChildren();
  }
  details.ontoggle = render;
  return {
    show(data,program) {
      const {trace,failure} = data;
      if (!trace) return clear();
      host.hidden = false;
      current = {trace,program,failed:!!failure,failure,scopes:data.scopes ?? []};
      if (failure) page = 'error';
      const count = trace.afterCount ?? trace.after.length;
      caption.textContent = [trace.op, (trace.beforeCount ?? trace.before.length)+' → '+count+' operands',
        count ? trace.after[0]?.type : ''].filter(Boolean).join(' · ');
      reason.textContent = failure ? 'Error' : trace.reason || '';
      render();
    },
    clear,
    enabled(active) {
      live = active;
      for (const control of body.querySelectorAll('button,input')) control.disabled = !live;
    }
  };
}
