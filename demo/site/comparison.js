// A comparison holds two completed previews in this tab, never their programs.
// Keep the sample grid independent of CSS size, device scale and window resizing.
export function sampleSize({width,height}) {
  const longest = Math.max(width,height);
  return [width,height].map(n => Math.max(1, Math.round(n / longest * 512)));
}

export function sameBounds(a,b) {
  return ['x','y','width','height'].every(key => a[key] === b[key]);
}

// Both samples have already been composited over white paper. Keep a faint
// outline of unchanged ink so isolated differences are easy to locate.
export function markDifferences(a,b,out) {
  let count = 0;
  for (let i = 0; i < a.length; i += 4) {
    if (a[i] !== b[i] || a[i+1] !== b[i+1] || a[i+2] !== b[i+2]) {
      count++;
      out[i] = 192;
      out[i+1] = 39;
      out[i+2] = 24;
    } else {
      out[i] = out[i+1] = out[i+2] = 204 + Math.round((a[i] + a[i+1] + a[i+2]) / 15);
    }
    out[i+3] = 255;
  }
  return count;
}

export function summarize({engine,step,viewport,report}) {
  const uses = new Map();
  let total = 0;
  for (const {kind,name,resolved,count} of report.resources) {
    // The same lookup at two source offsets is still one resource.
    const key = JSON.stringify([kind,name,resolved]);
    uses.set(key,(uses.get(key) ?? 0) + count);
    total += count;
  }
  const metrics = {
    Steps:step, 'Replay time (ns)':report.elapsedNanos, 'Work units':report.work, 'Drawings':report.drawings,
    'Local VM units':report.localVm, 'Global VM units':report.globalVm,
    'Peak VM units':report.peakVm, 'Peak stack':report.peakStack,
    'Glyph cache (B)':report.glyphBytes, 'Path cache (B)':report.pathBytes,
    'SVG (B)':report.svgBytes, 'Distinct resources':uses.size, 'Resource operations':total
  };
  const costs=new Map((report.lines ?? []).map(row=>[row.line,row.work]));
  return {engine,viewport:{...viewport},metrics,uses,costs,truncated:report.truncated};
}

function node(tag,text,id) {
  const item = document.createElement(tag);
  if (text !== undefined) item.textContent = text;
  if (id) item.id = id;
  return item;
}

async function sample(version) {
  const image = new Image();
  const url = URL.createObjectURL(new Blob([version.svg], {type:'image/svg+xml'}));
  version.cancel = () => image.removeAttribute('src');
  try {
    image.src = url;
    await image.decode();
    const canvas = node('canvas');
    [canvas.width,canvas.height] = sampleSize(version.viewport);
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = 'white';
    ctx.fillRect(0,0,canvas.width,canvas.height);
    ctx.drawImage(image,0,0,canvas.width,canvas.height);
    delete version.svg; // The cached canvas suffices for subsequent comparisons.
    return canvas;
  } finally {
    URL.revokeObjectURL(url);
    delete version.cancel;
  }
}

function figure(caption,canvas) {
  const frame = node('figure');
  canvas.setAttribute('role','img');
  canvas.setAttribute('aria-label',caption);
  frame.append(canvas,node('figcaption',caption));
  return frame;
}

function difference(left,right) {
  const {width,height} = left;
  const pixels = canvas => canvas.getContext('2d').getImageData(0,0,width,height).data;
  const canvas = node('canvas',undefined,'differencePreview');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  const output = ctx.createImageData(width,height);
  const count = markDifferences(pixels(left),pixels(right),output.data);
  ctx.putImageData(output,0,0);
  return {canvas,count};
}

function describe(label,{engine,viewport:{x,y,width,height}}) {
  return label + ' · ' + (engine === 'js' ? 'JavaScript' : 'Wasm GC') +
    ' · ' + width + ' × ' + height + ' pt at (' + x + ', ' + y + ')';
}

function totals(a,b) {
  const table = node('table',undefined,'comparisonMetrics');
  table.createCaption().textContent = 'Completed runs · change from baseline';
  const heading = table.createTHead().insertRow();
  for (const label of ['Measure','Baseline','Current','Change']) {
    const th = node('th',label);
    th.scope = 'col';
    heading.append(th);
  }
  const partial = a.truncated || b.truncated;
  const body = table.createTBody();
  for (const [label,left] of Object.entries(a.metrics)) {
    if (partial && (label === 'Distinct resources' || label === 'Resource operations')) continue;
    const row = body.insertRow(), right = b.metrics[label];
    const th = node('th',label);
    th.scope = 'row';
    row.append(th);
    row.insertCell().textContent = left;
    row.insertCell().textContent = right;
    row.insertCell().textContent = (right > left ? '+' : '') + (right-left);
  }
  return table;
}

export function lineChanges(a,b) {
  return [...new Set([...a.keys(),...b.keys()])].filter(Boolean).map(number=>({
    number,delta:(b.get(number) ?? 0)-(a.get(number) ?? 0)
  })).filter(item=>item.delta).sort((a,b)=>Math.abs(b.delta)-Math.abs(a.delta) || a.number-b.number);
}

function changes(a,b) {
  const details=node('details');
  if (a.truncated || b.truncated) {
    details.hidden=true;
    return details;
  }
  const lines=lineChanges(a.costs,b.costs);
  const list=node('ul');
  for (const {number,delta} of lines.slice(0,20))
    list.append(node('li','Line '+number+' · '+(delta>0 ? '+' : '')+delta+' work units'));
  details.append(node('summary','Changed line costs ('+lines.length+')'),
    node('p','Largest 20 changes by line number. Check for inserted or moved lines. Timing includes profiling overhead.'),list);
  return details;
}

function resources(a,b) {
  if (a.truncated || b.truncated) {
    return node('p','Partial profile. Resource counts and changes are unavailable.');
  }
  const list = node('ul');
  for (const key of new Set([...a.uses.keys(),...b.uses.keys()])) {
    const left = a.uses.get(key) ?? 0, right = b.uses.get(key) ?? 0;
    if (left === right) continue;
    const [kind,name,resolved] = JSON.parse(key);
    const resolution = resolved && name !== resolved ? ' → ' + resolved : '';
    list.append(node('li',kind + ' · ' + name + resolution + ' · ' + left + ' → ' + right));
  }
  if (!list.childElementCount) return node('p','Resource operations are unchanged.');
  const details = node('details');
  details.append(node('summary','Changed resource usage (' + list.childElementCount + ')'),list);
  return details;
}

export function comparison(container) {
  let baseline, current;
  container.classList.add('comparison');
  const tools = node('div');
  tools.className = 'tools';
  const pin = node('button','Pin baseline','pinBaseline');
  const discard = node('button','Discard baseline','discardBaseline');
  pin.type = discard.type = 'button';
  tools.append(node('h3','Compare versions'),pin,discard);
  const status = node('p','','comparisonStatus');
  status.setAttribute('role','status');
  const previews = node('div');
  previews.className = 'comparison-previews';
  const count = node('p','','differenceCount');
  count.setAttribute('role','status');
  const values = node('div');
  container.append(tools,status,previews,count,values);

  async function paint(a,b) {
    try {
      const [left,right] = await Promise.all([a.preview ??= sample(a), b.preview ??= sample(b)]);
      if (a !== baseline || b !== current) return;
      previews.append(figure(describe('Baseline',a),left),figure(describe('Current',b),right));
      if (!sameBounds(a.viewport,b.viewport)) {
        count.textContent = 'Page bounds differ. Match the size and origin to compare pixels.';
        return;
      }
      const result = difference(left,right);
      previews.append(figure('Changed pixels in red',result.canvas));
      count.dataset.changed = result.count;
      count.textContent = result.count + ' changed pixels in the ' + left.width + ' × ' + left.height +
        ' sample on white paper.';
    } catch {
      if (a === baseline && b === current) count.textContent = 'Unable to compare these previews.';
    }
  }

  function refresh() {
    pin.disabled = !current || !!baseline;
    discard.hidden = !baseline;
    previews.replaceChildren();
    count.textContent = '';
    delete count.dataset.changed;
    values.replaceChildren();
    if (!baseline) {
      status.textContent = current ? 'Pin this run to compare it with your next edit.' :
        'Complete a profile to pin a baseline.';
    } else if (!current || current === baseline) {
      status.textContent = 'Baseline pinned in this tab. Edit your program and complete a new profile.';
    } else {
      status.textContent = baseline.engine === current.engine ? '' : 'The two runs used different engines.';
      values.append(totals(baseline,current),changes(baseline,current),resources(baseline,current));
      count.textContent = 'Comparing previews…';
      paint(baseline,current);
    }
  }

  function update(run) {
    if (current !== baseline) current?.cancel?.();
    current = run?.complete ? {...summarize(run),svg:run.svg} : undefined;
    refresh();
  }
  pin.onclick = () => {
    baseline = current;
    refresh();
    discard.focus({preventScroll:true});
  };
  discard.onclick = () => {
    baseline.cancel?.();
    baseline = undefined;
    refresh();
    if (current) pin.focus({preventScroll:true});
  };
  refresh();
  return {update, clear:() => update()};
}
