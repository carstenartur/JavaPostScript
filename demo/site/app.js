import printers from './engine/printer-examples.js';
import {createWorker,attach,reveal} from './platform.js';
import {documentSource, readProgram} from './source.js';
import { editor } from "./highlight.js";
import {editorTools} from './editor-tools.js';
import {drawingTools,paintPicker} from './drawings.js';
import {frameHistory} from './frame-history.js';
import {operatorHelp} from './operator-help.js';
import {createInspector} from './inspector.js';
import {levelReport} from './level-report.js';

const examples = [
`% Orbit — rotate a Bézier curve
240 240 translate
2 setlinewidth
72 {
  0.02 0.42 0.40 setrgbcolor
  newpath 38 0 moveto
  80 265 226 185 202 0 curveto
  stroke
  5 rotate
} repeat
1 0.32 0.12 setrgbcolor
0 0 32 0 360 arc fill`,
`% Signal — superimposed sine waves
2 setlinewidth
0 2 32 {
  /i exch def
  0.15 i 50 div 0.78 setrgbcolor
  newpath
  0 5 400 {
    /x exch def
    x 40 add
    x i 6 mul add sin 92 mul
    136 add i 6 mul add
    x 0 eq { moveto } { lineto } ifelse
  } for
  stroke
} for`,
`% Steps — transform a square
240 240 translate
0 1 27 {
  /i exch def
  i 2 mod 0 eq
    { 0.95 0.35 0.16 setrgbcolor }
    { 1 0.92 0.75 setrgbcolor }
  ifelse
  -200 -200 400 400 rectfill
  6 rotate
  0.9 0.9 scale
} for`,
`% Step through a procedure and watch the stack
/square { dup mul } bind def
/side 12 square def
0.02 0.42 0.40 setrgbcolor
240 240 translate
4 {
  8 8 side side rectfill
  90 rotate
} repeat
side 2 div`,
`% Profile lab — pin a baseline, change 4 to 7, render again
save
1000 array pop
restore
/GaramondNo8-Reg 18 selectfont
40 40 400 400 rectclip
240 240 translate
4 setlinewidth
[8 4] 0 setdash
0.02 0.42 0.40 setrgbcolor
4 {
  10 10 120 120 rectstroke
  90 rotate
} repeat`,
...Object.values(printers)
];
const byId = id => document.getElementById(id);
const code = byId('code'), image = byId('image'), save = byId('save');
const status = byId('status'), example = byId('example'), engine = byId('engine');
const debug = byId('debug'), play = byId('play'), run = byId('run');
const view = editor(code, byId('colors'));
let worker, timer, url, playback, playing = false, busy = false, frame;

const stops = new Map(), scopes = byId('scopes'), filter = byId('filter');
let program, opened, pendingFile = 0;
const note = byId('fileNote'), trace = byId('trace');
const profile = byId('profile'), trigger = byId('trigger'), argument = byId('argument');
const languageLevel = byId('languageLevel');
const access = byId('watchAccess'), watchKey = byId('watchKey');
const help = operatorHelp({code,layer:byId('colors'),host:byId('operatorHelp'),
  level:()=>Number(languageLevel.value),reveal:offset=>view.reveal(offset)});
const levels = levelReport({host:byId('levelReport'),button:byId('runLevels'),
  source:()=>program,engine,reveal:revealCost});
function watchStatus() {
  byId('watchStatus').textContent = access.value==='NONE' ? '' :
    ' · '+access.selectedOptions[0].textContent+' '+watchKey.value.trim();
}
access.onchange = watchKey.oninput = watchStatus;
const details = createInspector({host:byId('stepInspector'),reveal:revealCost,
  seek:step=>seek(step),watch:name=>{
    access.value=name.startsWith('#')?'MUTATE':'ANY';
    watchKey.value=name;
    byId('debugWatch').open=true;
    watchStatus();
  }
});
let reports;
function revealCost(offset) {
  const start = program.toEditor(offset);
  view.focus(start);
  reveal(program.raw,offset);
  view.reveal(start,undefined,!matchMedia('(pointer: coarse)').matches);
  code.scrollIntoView({block:'center'});
}
trigger.onchange = () => {
  const kind = trigger.value;
  const numeric = ['VM','DRAWINGS','PAGE'].includes(kind);
  argument.hidden = kind === 'NONE';
  argument.inputMode = numeric ? 'numeric' : 'text';
  argument.value = {NONE:'',VM:'8000',VARIABLE:'side',OPERATOR:'rectfill',DRAWINGS:'1',
    PAGE:'1',POINT:'20,20',REGION:'0,0,40,40'}[kind];
  byId('conditionHint').textContent = ({
    NONE:'Use Continue or Play to check conditions.',
    VM:'Total logical units, crossing from below.',
    VARIABLE:'Watch a name such as side, without a slash.',
    OPERATOR:'Use an exact operator name, such as rectfill.',
    DRAWINGS:'Current page, crossing from below.',
    PAGE:'Count explicit output pages, including copies.',
    POINT:'Enter x,y in page points or choose Break at point below the preview.',
    REGION:'Enter x,y,width,height in page points. Tests 5 × 5 cell centers.'
  })[kind];
};
function profileRequest(check) {
  if (!check || !debug.checked || trigger.value === 'NONE') return {trigger:'NONE',argument:''};
  const value = argument.value.trim();
  const numeric = ['VM','DRAWINGS','PAGE'].includes(trigger.value);
  const size = {POINT:2,REGION:4}[trigger.value];
  const fields = value.split(',');
  const invalid = size && ((fields.length !== size && fields.length !== size + 1)
    || fields.some((v,i) => !v.trim() || !Number.isFinite(+v) || (i >= 2 && +v <= 0)));
  if (!value || invalid || (numeric && (!/^[0-9]+$/.test(value) || +value <= 0 || !Number.isSafeInteger(+value)))) {
    pause();
    status.className = 'error';
    status.textContent = numeric ? 'Enter a positive integer threshold.' : size ? 'Check the coordinates and size.'
      : 'Enter a name for the condition.';
    argument.focus();
    return null;
  }
  return {trigger:trigger.value,argument:value};
}
const tools = editorTools(code, view, () => program, raw => {
  code.value = raw;
  edit(raw);
  code.focus();
});
const picker = paintPicker(image,viewport,(kind,coordinates) => {
  stop();
  frame = undefined;
  profile.checked = debug.checked = true;
  debugControls();
  trigger.value = kind;
  trigger.onchange();
  argument.value = coordinates;
  seek(100000,[...stops.keys()]);
},pause);
const drawings = drawingTools({image,view,reveal,source:() => program,viewport,request:queryDrawing,
  jump:step => {
    if (busy) return;
    pause();
    debug.checked = true;
    debugControls();
    seek(step);
  }
});
const historyPanel = frameHistory({
  image, viewport, pause,
  replay:step => { pause(); seek(step); },
  inspect:point => drawings.atPoint(point),
  reveal:offset => view.reveal(offset,undefined,!matchMedia('(pointer: coarse)').matches)
});
function queryDrawing(query,receive) {
  if (busy || !trace.checked || !worker) return;
  pause();
  busy = true;
  buttons();
  const current = worker;
  timer = setTimeout(() => fail('Selection timed out.'), 5000);
  current.onmessage = ({data}) => {
    if (current !== worker) return;
    clearTimeout(timer);
    busy = false;
    buttons();
    receive(data);
  };
  current.postMessage({query});
}
function setProgram(raw) {
  program = documentSource(raw);
  const {width, height} = viewport();
  byId('bounds').textContent = width + ' × ' + height + ' pt';
}
function viewport() {
  return program.viewport ?? {x: 0, y: 0, width: opened ? 612 : 480, height: opened ? 792 : 480};
}
function showStops() {
  view.mark(stops);
  byId('breaks').hidden = !debug.checked || !stops.size;
  byId('markers').replaceChildren(...Array.from(stops, ([pos, name]) => {
    const item = textNode('button', 'L' + program.line(pos) + ' · ' + name + ' ×');
    item.title = 'Remove breakpoint';
    item.onclick = () => { stops.delete(pos); showStops(); };
    return item;
  }));
}
function toggleStop() {
  const pos = view.cursor();
  if (pos === undefined) {
    status.textContent = 'Place the caret on an executable token.';
    return;
  }
  if (!stops.delete(pos)) {
    if (stops.size >= 256) {
      status.textContent = 'Remove a breakpoint first (limit 256).';
      return;
    }
    stops.set(pos, code.value.slice(pos, pos + 24).split(/\s/)[0]);
  }
  showStops();
}
function bindings() {
  const scope = frame?.scopes[Number(scopes.value)];
  const query = filter.value.toLowerCase();
  const matches = scope?.entries.filter(entry => entry.toLowerCase().includes(query)) ?? [];
  byId('bindings').textContent = query && !matches.length ? 'No matches' : matches.join('\n');
}
function inspectStacks(data) {
  const previous = scopes.selectedIndex > 0 ? scopes.value : null;
  scopes.replaceChildren(...data.scopes.map(({name,entries}, i) =>
    new Option(i + ' · ' + name + ' (' + entries.length + ')', String(i))).reverse());
  if (previous !== null && Number(previous) < scopes.length) scopes.value = previous;
  byId('dictCount').textContent = data.dicts + ' · top first';
  bindings();
  byId('depth').textContent = data.depth + ' · top first';
  byId('calls').replaceChildren(...data.calls.slice().reverse().map(call => {
    const location = call.at < 0 ? 'generated' : 'L' + program.line(program.toEditor(call.at));
    return textNode('li', call.name + ' · ' + location + ' · ' + call.index + '/' + call.length);
  }));
}

function buttons() {
  const end = frame && (!frame.next || frame.failure);
  picker.enable(!busy);
  historyPanel.enable(!busy,trace.checked);
  details.enabled(!busy && !playing);
  byId('out').disabled = busy || playing || !!end || !Number(frame?.depth);
  for (const id of ['step', 'over', 'until', 'continue']) byId(id).disabled = busy || playing || !!end;
  byId('back').disabled = busy || playing || !frame?.step;
  play.disabled = !playing && (busy || !!end);
  play.textContent = playing ? 'Pause' : 'Play';
}
function pause() {
  playing = false;
  clearTimeout(playback);
  buttons();
}
function stop() {
  clearTimeout(timer);
  worker?.terminate();
  worker = undefined;
  busy = false;
  pause();
}
function removePreview() {
  picker.clear();
  if (trace.checked || image.classList.contains('pickable')) drawings.reset();
  if (url) URL.revokeObjectURL(url);
  url = undefined;
  image.hidden = save.hidden = true;
  save.removeAttribute('href');
}
function clear(keepWorker=false) {
  historyPanel.clear();
  details.clear();
  levels.clear();
  help.pause(null);
  byId('sessionStatus').textContent = '';
  if(keepWorker===true) pause();
  else stop();
  removePreview();
  reports?.clear();
  frame = undefined;
  view.focus(-1);
  if (program) tools.runtime();
  for (const key of ['position', 'stack', 'size', 'bindings', 'state', 'scopes', 'calls', 'depth', 'dictCount']) byId(key).replaceChildren();
  status.className = '';
  status.textContent = 'Edited · Render to update';
  buttons();
}
function fail(message) {
  stop();
  removePreview();
  reports?.clear();
  status.className = 'error';
  status.textContent = message;
  const offset = /\[source offset (\d+)/.exec(message);
  tools.runtime(message,offset ? Number(offset[1]) : -1);
}
function textNode(tag, text) {
  const node = document.createElement(tag);
  node.textContent = text;
  return node;
}
function numbers(text) {
  return text.split(' ').map(value => Number(Number(value).toFixed(4))).join(' ');
}
function inspect(data) {
  details.show(data,program);
  const binding=data.trace?.binding;
  data.offset = program.toEditor(data.offset);
  help.pause(binding?.name?{offset:data.offset,name:binding.name,binding:binding.scope,
    definition:binding.offset>=0?program.toEditor(binding.offset):undefined}:null);
  byId('sessionStatus').textContent=data.trace?.cached?'Cached':data.trace?.resumed?'Resumed':'Replayed';
  frame = data;
  historyPanel.capture(data,program);
  view.focus(data.offset);
  if (data.offset >= 0) reveal(program.raw,program.toSource(data.offset));
  const line = data.offset < 0 ? '' : ' · Line ' + program.line(data.offset);
  byId('position').textContent = 'Step ' + data.step + line +
    (data.hit ? ' · ' + (data.trace?.reason || data.report?.reason || 'Breakpoint') : '') + (data.failure ? ' · Error' : data.next ? ' · Next ' + data.next : ' · Finished');
  byId('size').textContent = data.count + ' · top first';
  byId('stack').replaceChildren(...data.stack.map(item => textNode('li', item)));
  byId('stack').scrollTop = 0;
  inspectStacks(data);
  const facts = {Procedures: data.depth, Dictionaries: data.dicts, 'Budget left': data.remaining,
    'Line width': numbers(data.width), RGB: numbers(data.color), CTM: numbers(data.matrix)};
  byId('state').replaceChildren(...Object.entries(facts).flatMap(([key, value]) =>
    [textNode('dt', key), textNode('dd', value)]));
  if (data.hit || data.failure || !data.next) pause();
  if (playing) playback = setTimeout(advance, 180);
  buttons();
}
function advance() {
  seek(frame ? frame.step + Number(byId('speed').value) : 0, [...stops.keys()]);
}
const printerFields=['printerName','printerSerial','printerOffset','printerTime'].map(byId);
for(const field of printerFields) field.oninput=()=>clear();
function seek(step, targets, maxDepth=-1) {
  if (busy) return;
  if(printerFields.some(field=>!field.checkValidity())){
    byId('printerSettings').open=true;
    printerFields.find(field=>!field.checkValidity()).reportValidity();
    pause();
    return;
  }
  const [name,serial,offset,time]=printerFields.map(field=>field.value);
  const printer=printerFields.some(field=>field.value!==field.defaultValue)
    ? [name,Number(serial),Number(offset),time?String(Date.parse(time+'Z')):''] : null;
  const request = profile.checked ? profileRequest(targets !== undefined) : undefined;
  if (request === null) return;
  const level=Number(languageLevel.value);
  const watch=debug.checked && targets!==undefined && access.value!=='NONE'
    ? {access:access.value,key:watchKey.value.trim()} : undefined;
  if (watch && !watch.key) {
    pause();
    byId('debugWatch').open=true;
    status.className='error';
    status.textContent='Enter a name, #id or * to watch.';
    watchKey.focus();
    return;
  }
  if (!code.value.trim()) return fail('Enter a PostScript program.');
  busy = true;
  buttons();
  tools.runtime();
  status.className = '';
  status.textContent = 'Rendering…';
  const needsDevice = printer || /%(Calendar|JavaPostScript)%|\b(productversion|version|revision|currentsystemparams|currentdevparams|serialnumber)\b/.test(program.raw);
  try {
    const current = worker ??= createWorker(needsDevice || level || debug.checked || trace.checked || profile.checked
      ? './debug-worker.js' : './engine/worker.js');
    // The full-page reports draw hundreds of individual Type 3 glyphs.
    const report=program.raw===printers['interpreter-diagnostics'] || program.raw===printers['printer-configuration'];
    timer = setTimeout(() => fail('Time limit reached. Try a simpler program.'), report ? 15000 : 5000);
    current.onerror = () => {
      if (current === worker) fail('Renderer unavailable. Try JavaScript or reload.');
    };
    current.onmessage = async ({data}) => {
      if (current !== worker) return;
      clearTimeout(timer);
      if (data.report && !reports) {
        try {
          const {profileTools} = await import('./profile-tools.js');
          if (current !== worker) return;
          reports = profileTools(revealCost);
        } catch {
          if (current === worker) fail('Unable to load profiling tools.');
          return;
        }
      }
      busy = false;
      if (typeof data.svg !== 'string') return fail(data.error || 'Rendering failed.');
      if (data.svg.length > 4000000) return fail('Output exceeds the demo limit.');
      if (data.failure) tools.runtime(data.failure,data.offset);
      if (data.report) reports.show(data,engine.value,viewport(),program);
      if (debug.checked) inspect(data);
      else if (!trace.checked) stop();
      else buttons();
      removePreview();
      url = URL.createObjectURL(new Blob([data.svg], {type:'image/svg+xml'}));
      image.src = save.href = url;
      image.hidden = false;
      byId('coordinateTools').hidden = false;
      if (trace.checked) drawings.reset(data.drawings);
      save.hidden = !!data.failure;
      status.className = data.failure ? 'error' : '';
      status.textContent = data.failure || (debug.checked ? 'Debug preview · ' : profile.checked ? 'Profiled · ' : trace.checked ? 'Inspected · ' : 'Rendered · ') +
        engine.selectedOptions[0].textContent;
    };
    current.postMessage({id: 1, level, printer, debug:debug.checked, watch, maxDepth, trace:trace.checked, source: program.raw, engine: engine.value, step,
      stops: (targets ?? []).map(program.toSource), resume: frame && step>frame.step ? frame.step + 1 : 0,
      ...(request && {profile:request}),
      options: {...viewport(), budget: 100000}});
  } catch (error) {
    fail(error.message);
  }
}
function restart() {
  clear();
  seek(debug.checked ? 0 : 100000);
}
let edited = false;
function reset() {
  edited = false;
  clear();
  stops.clear();
  filter.value = '';
  byId('linkText').hidden = true;
  byId('linkText').value = byId('linkStatus').textContent = '';
  byId('local').textContent = opened?.linked ? 'Debugger link' : 'Local file';
  const raw = opened ? opened.raw : examples[example.selectedIndex];
  setProgram(raw);
  code.value = raw;
  code.scrollTop = code.scrollLeft = 0;
  view.refresh();
  help.refresh();
  tools.changed();
  showStops();
  const embedded = byId('embedded');
  embedded.hidden = !opened?.preview;
  if (opened?.preview) embedded.textContent = 'Save embedded ' + opened.preview.format.toUpperCase() + ' preview';
  if (opened) {
    note.hidden = false;
    note.textContent = opened.name + (opened.linked ? ' · review before running · ' : ' · local file · ') +
      (program.viewport ? 'DSC bounds' : 'default page size') +
      (opened.offset ? ' · DOS EPS · program at byte ' + opened.offset : '');
    status.textContent = 'Ready. Only run files you trust.';
  } else {
    note.hidden = true;
    restart();
  }
}
byId('reset').onclick = reset;
example.onchange = () => { pendingFile++; opened = undefined; reset(); };
byId('open').onclick = () => byId('file').click();
byId('embedded').onclick = () => {
  if (!opened?.preview) return;
  const {format,bytes} = opened.preview;
  const link = document.createElement('a');
  link.href = URL.createObjectURL(new Blob([bytes],{type:'application/octet-stream'}));
  link.download = 'original-preview.' + format;
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href),1000);
};
byId('file').onchange = async event => {
  const file = event.target.files[0];
  event.target.value = '';
  if (!file) return;
  const request = ++pendingFile;
  try {
    const contents = await readProgram(file);
    if (pendingFile !== request) return;
    opened = {name:file.name, ...contents};
    example.selectedIndex = examples.length;
    reset();
  } catch (error) {
    if (pendingFile !== request) return;
    note.hidden = false;
    note.textContent = error.message;
  }
};
byId('toggle').onclick = toggleStop;
byId('removeAll').onclick = () => {stops.clear(); showStops();};
byId('continue').onclick = () => seek(100000, [...stops.keys()]);
scopes.onchange = filter.oninput = bindings;
code.onkeydown = event => {
  if (debug.checked && event.key === 'F9') {
    event.preventDefault();
    toggleStop();
  }
};
function changeMode() {
  if (!opened || (debug.checked && !opened.linked)) return restart();
  clear();
  status.textContent = 'Ready. Only run files you trust.';
}
byId('first').onclick = () => {
  // A new job on the same virtual device. A busy worker must be cancelled.
  if(!worker || busy || !debug.checked) return restart();
  clear(true);
  worker.postMessage({restart:true});
  seek(0);
};
engine.onchange = changeMode;
languageLevel.onchange = () => {
  help.refresh();
  tools.changed();
  clear();
  status.textContent = 'Language changed · Render or step to run';
};
run.onclick = () => {
  if(debug.checked) pause();
  else stop();
  seek(100000);
};
function debugControls() {
  document.body.classList.toggle('debugging', debug.checked);
  for (const id of ['controls','inspector','guide','timeline','debugWatch']) byId(id).hidden = !debug.checked;
  showStops();
  run.textContent = debug.checked ? 'Run to end' : '▶ Render';
  byId('drawingTools').hidden = !trace.checked;
  byId('profileArea').hidden = !profile.checked;
  byId('conditionTools').hidden = !debug.checked || !profile.checked;
}
debug.onchange = () => {
  debugControls();
  changeMode();
};
profile.onchange = () => {
  debugControls();
  clear();
  status.textContent = profile.checked ? 'Ready · Render to profile, or use Debug to step' : 'Ready · Render to update';
};
trace.onchange = () => {
  debugControls();
  clear();
  status.textContent = trace.checked ? 'Ready · Render to inspect drawings' : 'Ready · Render to update';
};
byId('step').onclick = () => seek((frame?.step ?? -1) + 1);
byId('over').onclick = () => frame ? seek(100000,[...stops.keys()],Number(frame.depth)) : seek(0);
byId('out').onclick = () => seek(100000,[...stops.keys()],frame.depth-1);
byId('back').onclick = () => seek(frame.step - 1);
byId('until').onclick = () => {
  const offset = view.cursor();
  if (offset === undefined) {
    status.textContent = 'Place the caret on an executable token.';
    return;
  }
  seek(100000, [...stops.keys(), offset]);
};
play.onclick = () => {
  if (playing) return pause();
  playing = true;
  advance();
};
code.oninput = () => edit(code.value);
function edit(raw) {
  edited = true;
  byId('linkText').hidden = true;
  byId('linkText').value = byId('linkStatus').textContent = '';
  pendingFile++;
  clear();
  setProgram(raw);
  view.schedule();
  help.refresh();
  tools.changed();
  if (stops.size) {
    stops.clear();
    showStops();
    status.textContent = 'Edited · Breakpoints cleared';
  }
}
attach({
  version:byId('version'),
  example:reset,
  source:()=>program.raw,
  edited:()=>edited,
  snapshot(file) {
    opened = file;
    pendingFile++;
    example.selectedIndex = examples.length;
    debug.checked = true;
    trace.checked = profile.checked = !file.linked;
    debugControls();
    reset();
  }
});
