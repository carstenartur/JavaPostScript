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
} for`
];
const byId = id => document.getElementById(id);
const code = byId('code'), image = byId('image'), save = byId('save');
const status = byId('status'), example = byId('example'), engine = byId('engine');
let worker, timer, url;

function clear() {
  clearTimeout(timer);
  worker?.terminate();
  worker = undefined;
  if (url) URL.revokeObjectURL(url);
  url = undefined;
  image.hidden = save.hidden = true;
  save.removeAttribute('href');
  status.className = '';
  status.textContent = 'Edited · Render to update';
}

function render() {
  clear();
  const fail = message => {
    clear();
    status.className = 'error';
    status.textContent = message;
  };
  if (!code.value.trim()) return fail('Enter a PostScript program.');
  status.textContent = 'Rendering…';
  try {
    const current = new Worker('./engine/worker.js', {type: 'module'});
    worker = current;
    timer = setTimeout(() => fail('Time limit reached. Try a simpler program.'), 5000);
    current.onerror = () => {
      if (current === worker) fail('Renderer unavailable. Try JavaScript or reload.');
    };
    current.onmessage = ({data}) => {
      if (current !== worker) return;
      clear();
      if (typeof data.svg !== 'string') return fail(data.error || 'Rendering failed.');
      if (data.svg.length > 4000000) return fail('Output exceeds the demo limit.');
      url = URL.createObjectURL(new Blob([data.svg], {type:'image/svg+xml'}));
      image.src = save.href = url;
      image.hidden = save.hidden = false;
      status.textContent = 'Rendered · ' + engine.selectedOptions[0].textContent;
    };
    current.postMessage({id: 1, source: code.value, engine: engine.value,
      options: {width: 480, height: 480, budget: 100000}});
  } catch (error) {
    fail(error.message);
  }
}
function reset() {
  code.value = examples[example.selectedIndex];
  render();
}
example.onchange = byId('reset').onclick = reset;
engine.onchange = byId('run').onclick = render;
code.oninput = clear;
fetch('./engine/package.json').then(r => r.json()).then(pkg => {
  byId('version').textContent = 'JavaPostScript ' + pkg.version;
});
reset();
