import { editor } from "./highlight.js";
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
side 2 div`
];
const byId = id => document.getElementById(id);
const code = byId('code'), image = byId('image'), save = byId('save');
const status = byId('status'), example = byId('example'), engine = byId('engine');
const debug = byId('debug'), play = byId('play'), run = byId('run');
const view = editor(code, byId('colors'));
let worker, timer, url, playback, playing = false, busy = false, frame;

function buttons() {
  const end = frame && (!frame.next || frame.failure);
  for (const id of ['step', 'until']) byId(id).disabled = busy || playing || !!end;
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
  if (url) URL.revokeObjectURL(url);
  url = undefined;
  image.hidden = save.hidden = true;
  save.removeAttribute('href');
}
function clear() {
  stop();
  removePreview();
  frame = undefined;
  view.focus(-1);
  for (const key of ['position', 'stack', 'size', 'bindings', 'state']) byId(key).replaceChildren();
  status.className = '';
  status.textContent = 'Edited · Render to update';
  buttons();
}
function fail(message) {
  stop();
  removePreview();
  status.className = 'error';
  status.textContent = message;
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
  frame = data;
  view.focus(data.offset);
  const line = data.offset < 0 ? '' : ' · Line ' + code.value.slice(0, data.offset).split('\n').length;
  byId('position').textContent = 'Step ' + data.step + line +
    (data.failure ? ' · Error' : data.next ? ' · Next ' + data.next : ' · Finished');
  byId('size').textContent = data.count + ' · top first';
  byId('stack').replaceChildren(...data.stack.map(item => textNode('li', item)));
  byId('stack').scrollTop = 0;
  byId('bindings').textContent = data.bindings.join('\n');
  const facts = {Procedures: data.depth, Dictionaries: data.dicts, 'Budget left': data.remaining,
    'Line width': numbers(data.width), RGB: numbers(data.color), CTM: numbers(data.matrix)};
  byId('state').replaceChildren(...Object.entries(facts).flatMap(([key, value]) =>
    [textNode('dt', key), textNode('dd', value)]));
  if (data.failure || !data.next) pause();
  if (playing) playback = setTimeout(() => seek(data.step + Number(byId('speed').value)), 180);
  buttons();
}
function seek(step, stopAt = -1) {
  if (busy) return;
  if (!code.value.trim()) return fail('Enter a PostScript program.');
  busy = true;
  buttons();
  status.className = '';
  status.textContent = 'Rendering…';
  try {
    const current = worker ??= new Worker(debug.checked ? './debug-worker.js' : './engine/worker.js',
      {type: 'module'});
    timer = setTimeout(() => fail('Time limit reached. Try a simpler program.'), 5000);
    current.onerror = () => {
      if (current === worker) fail('Renderer unavailable. Try JavaScript or reload.');
    };
    current.onmessage = ({data}) => {
      if (current !== worker) return;
      clearTimeout(timer);
      busy = false;
      if (typeof data.svg !== 'string') return fail(data.error || 'Rendering failed.');
      if (data.svg.length > 4000000) return fail('Output exceeds the demo limit.');
      if (debug.checked) inspect(data);
      else stop();
      removePreview();
      url = URL.createObjectURL(new Blob([data.svg], {type:'image/svg+xml'}));
      image.src = save.href = url;
      image.hidden = false;
      save.hidden = !!data.failure;
      status.className = data.failure ? 'error' : '';
      status.textContent = data.failure || (debug.checked ? 'Debug preview · ' : 'Rendered · ') +
        engine.selectedOptions[0].textContent;
    };
    current.postMessage({id: 1, source: code.value, engine: engine.value, step, stop: stopAt,
      options: {width: 480, height: 480, budget: 100000}});
  } catch (error) {
    fail(error.message);
  }
}
function restart() {
  clear();
  seek(0);
}
function reset() {
  code.value = examples[example.selectedIndex];
  code.scrollTop = code.scrollLeft = 0;
  view.refresh();
  restart();
}
example.onchange = byId('reset').onclick = reset;
engine.onchange = byId('first').onclick = restart;
run.onclick = () => {
  stop();
  seek(100000);
};
debug.onchange = () => {
  document.body.classList.toggle('debugging', debug.checked);
  for (const id of ['controls','inspector','guide']) byId(id).hidden = !debug.checked;
  run.textContent = debug.checked ? 'Run to end' : '▶ Render';
  restart();
};
byId('step').onclick = () => seek((frame?.step ?? -1) + 1);
byId('back').onclick = () => seek(frame.step - 1);
byId('until').onclick = () => {
  const offset = view.cursor();
  if (offset === undefined) {
    status.textContent = 'Place the caret on an executable token.';
    return;
  }
  seek((frame?.step ?? -1) + 1, offset);
};
play.onclick = () => {
  if (playing) return pause();
  playing = true;
  seek(frame ? frame.step + Number(byId('speed').value) : 0);
};
code.oninput = clear;
fetch('./engine/package.json').then(r => r.json()).then(pkg => {
  byId('version').textContent = 'JavaPostScript ' + pkg.version;
});
reset();
