// SVG uses a flipped y axis and the img is letterboxed with object-fit:contain.
export function pagePoint(rect, viewport, clientX, clientY) {
  const {width,height,x,y} = viewport;
  const scale = Math.min(rect.width / width, rect.height / height);
  if (!(scale > 0)) return null;
  const u = (clientX - rect.left - (rect.width - width * scale) / 2) / scale;
  const v = (clientY - rect.top - (rect.height - height * scale) / 2) / scale;
  return u >= 0 && u <= width && v >= 0 && v <= height ? [x + u, y + height - v, 1 / scale] : null;
}

// Capture the original preview scale before enabling the three-column debugger.
export function paintPicker(image, viewport, start, pause) {
  const get = id => document.getElementById(id);
  const buttons = {POINT:get('pickPoint'), REGION:get('pickRegion')};
  const hint = get('pickHint');
  let mode, corner;
  function choose(kind) {
    mode = kind;
    corner = undefined;
    image.classList.toggle('aiming', !!mode);
    for (const [name,button] of Object.entries(buttons)) button.setAttribute('aria-pressed',String(mode === name));
    hint.textContent = !mode ? '' : mode === 'POINT' ? 'Pick a point to replay until it is painted.'
      : 'Pick two opposite corners. The replay checks a 5 × 5 grid of samples.';
  }
  for (const [kind,button] of Object.entries(buttons)) {
    button.onclick = () => {
      pause();
      choose(mode === kind ? undefined : kind);
    };
  }
  image.addEventListener('click', event => {
    if (!mode) return;
    event.stopImmediatePropagation();
    const point = pagePoint(image.getBoundingClientRect(), viewport(), event.clientX, event.clientY);
    if (!point) {
      hint.textContent = 'Pick a position inside the page.';
      return;
    }
    let coordinates = point;
    if (mode === 'REGION') {
      if (!corner) {
        corner = point;
        hint.textContent = 'Pick the opposite corner.';
        return;
      }
      const [x,y,pixel] = point;
      const [x0,y0] = corner;
      if (x === x0 || y === y0) {
        hint.textContent = 'Choose a corner with a different x and y.';
        return;
      }
      coordinates = [Math.min(x,x0),Math.min(y,y0),Math.abs(x-x0),Math.abs(y-y0),pixel];
    }
    const kind = mode;
    choose();
    start(kind, coordinates.map(value => +value.toPrecision(10)).join(','));
  }, true);
  return {
    clear() {
      choose();
      get('coordinateTools').hidden = true;
    },
    enable(enabled) {
      for (const button of Object.values(buttons)) button.disabled = !enabled;
      if (!enabled) choose();
    }
  };
}

export function drawingTools({image,view,source,viewport,request,jump,reveal}) {
  const get = id => document.getElementById(id);
  const info = get('drawingInfo');
  const overlay = document.createElement('img');
  overlay.id = 'selection';
  overlay.alt = '';
  let selected, url, count = 0, generation = 0;
  function query(params) {
    const revision = generation;
    request(params, response => {
      if (revision !== generation) return;
      if (response.selection) display(response.selection);
      else clear(response.error || 'Selection failed.');
    });
  }
  function clear(note) {
    generation++;
    get('showSource').onclick = null;
    selected = undefined;
    if (url) URL.revokeObjectURL(url);
    url = undefined;
    overlay.remove();
    view.trace(-1);
    for (const id of ['showSource','nextDrawing','findAll','beforeDrawing','afterDrawing','clearDrawing']) get(id).hidden = true;
    info.textContent = note ?? (count + ' drawings · Click the preview or choose a source token.');
  }
  function reset(n = 0) {
    count = n;
    image.classList.toggle('pickable', n > 0);
    get('findDrawing').disabled = get('browseDrawings').disabled = !n;
    clear(n ? undefined : 'Inspect drawings on the next render.');
  }
  function display(hit) {
    if (!hit.matches.length) return clear('No drawing here.');
    clear();
    selected = hit;
    const doc = source();
    const callers = hit.calls.map(c => doc.toEditor(c.at));
    const at = doc.toEditor(hit.offset);
    const location = at < 0 ? 'Generated' : 'Line ' + doc.line(at);
    const chain = hit.calls.map((call,i) => call.name + (callers[i] < 0 ? '' : ' L' + doc.line(callers[i])));
    const group = hit.matches.length > 1 ?
      (hit.all ? ' · Showing all ' + hit.matches.length : ' · Match ' + (hit.active+1) + '/' + hit.matches.length) : '';
    info.textContent = hit.operator + ' · ' + location + ' · Occurrence ' + hit.occurrence +
      ' · Step ' + hit.step + group + (chain.length ? ' · ' + chain.join(' → ') : '');
    view.trace(at, hit.path.map(doc.toEditor), callers, hit.style.map(doc.toEditor));
    const target = at >= 0 ? at : callers.findLast(x => x >= 0);
    if (target >= 0) reveal?.(doc.raw,doc.toSource(target));
    // On touch screens picking must not summon the keyboard or move the page.
    const touch = matchMedia('(pointer: coarse)').matches;
    view.reveal(target, target, !touch);
    get('showSource').hidden = !(target >= 0);
    get('showSource').onclick = () => {
      const show = () => {
        if (selected !== hit) return;
        get('code').scrollIntoView({block:'center'});
        view.reveal(target, target, !touch);
      };
      // Some mobile browsers restore the last focused caret as the tap ends.
      if (touch) requestAnimationFrame(show);
      else show();
    };
    url = URL.createObjectURL(new Blob([hit.overlay],{type:'image/svg+xml'}));
    overlay.src = url;
    image.after(overlay);
    get('nextDrawing').hidden = hit.matches.length < 2;
    get('findAll').hidden = at < 0;
    get('beforeDrawing').hidden = get('clearDrawing').hidden = false;
    get('afterDrawing').hidden = hit.afterStep <= hit.step;
  }
  image.onclick = event => {
    if (!count) return;
    const point = pagePoint(image.getBoundingClientRect(), viewport(), event.clientX, event.clientY);
    if (point) query({point});
    else clear('Outside the page.');
  };
  get('browseDrawings').onclick = () => query({matches:Array.from({length:count}, (_,i) => i)});
  get('nextDrawing').onclick = () => query({matches:selected.matches,
    active:(selected.active+1) % selected.matches.length});
  get('findAll').onclick = () => query({offset:selected.offset,all:true});
  get('findDrawing').onclick = () => {
    const pos = view.cursor();
    if (pos === undefined) clear('Place the caret on a drawing command.');
    else query({offset:source().toSource(pos),all:true});
  };
  get('beforeDrawing').onclick = () => jump(selected.step);
  get('afterDrawing').onclick = () => jump(selected.afterStep);
  get('clearDrawing').onclick = () => clear();
  return {reset, atPoint:point => query({point})};
}
