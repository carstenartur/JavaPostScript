import {pagePoint} from './drawings.js';

// Keep compact text and the original SVG only. Avoid references to worker
// messages, profile reports or DOM nodes from older renders.
export function snapshot(data,program) {
  const values = new Map([
    ['Operand count',data.count],['Execution depth',data.depth],
    ['Dictionary count',data.dicts],['CTM',data.matrix],['RGB',data.color],
    ['Line width',data.width],['Drawings',data.drawings],['Budget left',data.remaining]
  ]);
  let cost = data.svg.length;
  let truncated = false;
  function put(key,value) {
    if (values.size >= 4096 || key.length + value.length > 16384) {
      truncated = true;
      return;
    }
    cost += key.length + value.length + 64;
    values.set(key,value);
  }
  data.stack.forEach((value,i) => put('Operand '+(i+1),value));
  data.calls.forEach(({name,index,length,at},i) => {
    const line = at < 0 ? 'generated' : 'L' + program.line(program.toEditor(at));
    put('Call '+(i+1),name+' · '+line+' · '+index+'/'+length);
  });
  const seen = new Map();
  for (const [i,scope] of data.scopes.entries()) {
    const label = scope.name+'['+i+']';
    if (seen.has(scope)) {
      put(label,'alias of '+seen.get(scope));
      continue;
    }
    seen.set(scope,label);
    for (const entry of scope.entries) {
      if (values.size >= 4096 || cost > data.svg.length + 250000) {
        truncated = true;
        break;
      }
      const at = entry.indexOf(' = ');
      if (at < 0) put(label,entry);
      else put(label+' /'+entry.slice(0,at),entry.slice(at+3));
    }
  }
  const {step,offset,svg} = data;
  const line = offset < 0 ? '' : ' · L'+program.line(offset);
  const event = data.failure ? 'Error' : data.next || 'Finished';
  const label = 'Step '+step+line+' · '+(data.hit ? 'Pause · ' : '')+event;
  return {step,offset,label,values,svg,cost,truncated};
}

export function record(frames,frame) {
  frames.push(frame);
  let cost = frames.reduce((sum,f) => sum+f.cost,0);
  while (frames.length > 48 || (cost > 6000000 && frames.length > 1)) cost -= frames.shift().cost;
}

export function changes(a,b) {
  const lines = [];
  if (a.truncated || b.truncated) lines.push('Partial comparison · large frame');
  for (const key of new Set([...a.values.keys(),...b.values.keys()])) {
    const before = a.values.get(key), after = b.values.get(key);
    if (before === after) continue;
    lines.push(key+'   '+(before ?? '—')+' → '+(after ?? '—'));
    if (lines.length === 200) {
      lines.push('Display limited to 200 rows.');
      break;
    }
  }
  return lines.join('\n') || 'No visible state changes.';
}

// One white-backed preview pixel per recorded SVG, sequentially. The
// overlay from drawing inspection never becomes part of the sample.
async function sample(svg,point,bounds) {
  const picture = new Image();
  const url = URL.createObjectURL(new Blob([svg],{type:'image/svg+xml'}));
  try {
    picture.src = url;
    await picture.decode();
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 1;
    const context = canvas.getContext('2d');
    context.fillStyle = 'white';
    context.fillRect(0,0,1,1);
    const x = Math.min(bounds.width-1,Math.floor(point[0]-bounds.x));
    const y = Math.min(bounds.height-1,Math.floor(bounds.height-point[1]+bounds.y));
    context.drawImage(picture,-x,-y,bounds.width,bounds.height);
    const rgb = context.getImageData(0,0,1,1).data.slice(0,3);
    return '#'+[...rgb].map(channel=>channel.toString(16).padStart(2,'0')).join('');
  } finally {
    URL.revokeObjectURL(url);
  }
}

export function frameHistory({image,viewport,pause,replay,inspect,reveal}) {
  const get = id => document.getElementById(id);
  const host = get('timeline'), count = get('frameCount'), delta = get('frameChanges');
  const from = get('frameFrom'), to = get('frameTo'), range = get('frameRange');
  const run = get('frameReplay'), source = get('frameSource'), reset = get('frameClear');
  const pick = get('framePick'), trace = get('frameTrace'), hint = get('frameHint'), pixels = get('framePixels');
  const frames = [];
  let point, picking, enabled = true, tracing, reading = false, baseline;

  function controls() {
    const target = frames[to.selectedIndex];
    run.disabled = !enabled || !target;
    source.disabled = !target || target.offset < 0;
    pick.disabled = !enabled || !frames.length;
    trace.hidden = !tracing || !point || !frames.length;
    trace.disabled = !enabled;
    reset.disabled = !frames.length;
    range.disabled = frames.length < 2;
  }
  function select() {
    controls();
    range.value = String(Math.max(0,to.selectedIndex));
    delta.textContent = frames.length < 2 ? 'Step or play to compare recorded pauses.'
      : changes(frames[from.selectedIndex],frames[to.selectedIndex]);
    for (const [i,li] of [...pixels.children].entries()) {
      if (i === to.selectedIndex) li.firstChild.setAttribute('aria-current','true');
      else li.firstChild.removeAttribute('aria-current');
    }
  }
  function choose(index) {
    to.selectedIndex = index;
    select();
  }
  function paint() {
    pixels.replaceChildren();
    if (!point) return;
    for (const [i,frame] of frames.entries()) {
      const row = document.createElement('li'), button = document.createElement('button');
      if (frame.rgb?.startsWith('#')) {
        const swatch = document.createElement('canvas');
        swatch.width = swatch.height = 1;
        const context = swatch.getContext('2d');
        context.fillStyle = frame.rgb;
        context.fillRect(0,0,1,1);
        button.append(swatch);
      }
      button.append(frame.step+' · '+(frame.rgb ?? '…'));
      button.title = frame.label;
      button.onclick = () => choose(i);
      if (i === to.selectedIndex) button.setAttribute('aria-current','true');
      row.append(button);
      pixels.append(row);
    }
  }
  async function measure() {
    if (reading) return;
    reading = true;
    try {
      while (point && host.open) {
        const frame = frames.find(f=>!f.rgb);
        if (!frame) break;
        const location = point;
        let rgb;
        try { rgb = await sample(frame.svg,location,viewport()); }
        catch { rgb = 'Unavailable'; }
        if (location === point) frame.rgb = rgb;
      }
    } finally {
      reading = false;
      paint();
    }
  }
  function render() {
    count.textContent = '· '+frames.length+' recorded';
    if (!frames.includes(baseline)) baseline = undefined;
    if (!host.open && frames.length) return;
    for (const menu of [from,to]) {
      menu.replaceChildren(...frames.map((f,i)=>new Option((i+1)+'. '+f.label,String(i))));
    }
    from.selectedIndex = baseline ? frames.indexOf(baseline) : Math.max(0,frames.length-2);
    to.selectedIndex = frames.length-1;
    range.max = String(Math.max(0,frames.length-1));
    select();
    paint();
    if (point) measure();
  }
  function arm(active) {
    picking = active;
    image.classList.toggle('tracking',active);
    pick.setAttribute('aria-pressed',String(active));
    hint.textContent = active ? 'Choose a position on the preview.'
      : point ? 'Page point '+point.slice(0,2).map(n=>n.toFixed(1)).join(', ')+' · preview RGB'
      : 'Select a frame to compare. Replay runs the source again.';
  }
  image.addEventListener('click',event => {
    if (!picking) return;
    event.stopImmediatePropagation();
    const location = pagePoint(image.getBoundingClientRect(),viewport(),event.clientX,event.clientY);
    if (!location) return;
    point = location;
    for (const frame of frames) delete frame.rgb;
    arm(false);
    paint();
    measure();
  },true);
  function clear() {
    frames.length = 0;
    point = baseline = undefined;
    arm(false);
    render();
  }
  for (const id of ['pickPoint','pickRegion']) get(id).addEventListener('click',()=>arm(false));
  host.ontoggle = () => {
    if (host.open) render();
    else arm(false);
  };
  from.onchange = () => { baseline = frames[from.selectedIndex]; select(); };
  to.onchange = select;
  range.oninput = () => choose(range.valueAsNumber);
  run.onclick = () => replay(frames[to.selectedIndex].step);
  source.onclick = () => reveal(frames[to.selectedIndex].offset);
  reset.onclick = clear;
  pick.onclick = () => {
    pause();
    const active = !picking;
    if (image.classList.contains('aiming')) {
      for (const id of ['pickPoint','pickRegion']) {
        const mode = get(id);
        if (mode.getAttribute('aria-pressed') === 'true') mode.click();
      }
    }
    arm(active);
  };
  trace.onclick = () => inspect(point);
  return {
    clear,
    capture(data,program) {
      record(frames,snapshot(data,program));
      render();
    },
    enable(ready,showTrace) {
      enabled = ready;
      tracing = showTrace;
      if (!ready && picking) arm(false);
      controls();
    }
  };
}
