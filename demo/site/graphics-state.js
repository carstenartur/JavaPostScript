// Graphics state at the current instruction. The diagrams live outside the drawing
// surface, so selection, hit testing and the downloaded SVG stay unchanged.
let serial = 0;
const caps = ['butt', 'round', 'square'], joins = ['miter', 'round', 'bevel'];
const fmt = value => Number.isFinite(value) ? String(+value.toPrecision(6)) : '—';
const vector = values => values.map(fmt).join(' ');

function svg(tag, attributes = {}) {
  const node = document.createElementNS('http://www.w3.org/2000/svg', tag);
  for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
  return node;
}

function figure(parent, label, description, viewBox) {
  const card = document.createElement('figure');
  const caption = document.createElement('figcaption');
  caption.textContent = label;
  const image = svg('svg', {role:'img', 'aria-label':description, viewBox});
  card.append(caption, image);
  parent.append(card);
  return image;
}

// Show the linear part with a shared scale, so shear and nonuniform scaling
// are visible even when the translated user origin is outside the viewport.
function axes(parent, matrix) {
  const [a,b,c,d,e,f] = matrix;
  const image = figure(parent, 'User axes', 'CTM ' + vector(matrix) +
    '. Origin at ' + vector([e,f]) + ' on the page.', '-68 -52 136 104');
  image.append(svg('path', {d:'M-58 0H58M0-44V44', stroke:'#ccd8d4', fill:'none'}));
  const size = Math.max(Math.hypot(a,b), Math.hypot(c,d));
  if (size > 0) {
    for (const [name, dx, dy, color] of [['X',a,-b,'#b33a20'], ['Y',c,-d,'#006957']]) {
      const x = dx / size * 33, y = dy / size * 33;
      if (!x && !y) continue;
      image.append(svg('line', {x1:0, y1:0, x2:x, y2:y, stroke:color, 'stroke-width':2.5}));
      const angle = Math.atan2(y,x);
      image.append(svg('path', {d:'M0 0L-7 -4V4Z', fill:color,
        transform:'translate(' + x + ' ' + y + ') rotate(' + angle * 180 / Math.PI + ')'}));
      const text = svg('text', {x:x + 11 * Math.cos(angle), y:y + 11 * Math.sin(angle) + 4,
        fill:color, 'text-anchor':'middle', 'font-size':12});
      text.textContent = name;
      image.append(text);
    }
  }
  image.append(svg('circle', {r:3, fill:'#142e31'}));
}

function intersection(parent, state, {x,y,width,height}) {
  const {clips,clipCount} = state;
  const label = clips ? 'Clip layers · ' + clipCount : 'Clip omitted · limit';
  const image = figure(parent, label, label + '. Green shows the visible page area.',
    [x, -y - height, width, height].join(' '));
  if (!clips) return;
  const defs = svg('defs');
  const page = svg('g', {transform:'scale(1 -1)'});
  image.append(defs, page);
  const box = {x, y, width, height};
  page.append(svg('rect', {...box, fill:'#d7dcd9'}));
  let group = page;
  // Each nested group intersects one more clip in page space. SVG's fill-rule
  // alone has no effect on a clipPath, which needs the separate clip-rule.
  for (const clip of clips) {
    const id = 'graphics-clip-' + (++serial);
    const mask = svg('clipPath', {id, clipPathUnits:'userSpaceOnUse'});
    if (clip.path) mask.append(svg('path', {d:clip.path, 'clip-rule':clip.evenOdd ? 'evenodd' : 'nonzero'}));
    defs.append(mask);
    const next = svg('g', {'clip-path':'url(#' + id + ')'});
    group.append(next);
    group = next;
  }
  group.append(svg('rect', {...box, fill:'#18816c'}));
}

function stroke(parent, state) {
  const {width,cap,join,dash,phase,rgb,miter} = state;
  const color = 'rgb(' + rgb.map(c => Math.round(c * 255)).join(',') + ')';
  const length = dash?.reduce((a,b) => a + b, 0);
  const sampleDash = dash && (!dash.length || (length >= 1 && length <= 10000));
  const label = state.pattern ? 'Base RGB · pattern active' :
    sampleDash ? 'Stroke sample · illustrative' : 'RGB · dash sample omitted';
  const sample = figure(parent, label, label + ' at width ' + fmt(width) + ', ' +
    caps[cap] + ' cap and ' + joins[join] + ' join.', '0 0 240 52');
  sample.append(svg('rect', {x:4,y:8,width:36,height:36,rx:4,fill:color,stroke:'#71807a'}));
  const line = svg('path', {d:'M56 33H109L127 14L145 33H228', fill:'none', stroke:color,
    'stroke-width':Math.min(16, Math.max(1, width)), 'stroke-linecap':caps[cap],
    'stroke-linejoin':joins[join], 'stroke-miterlimit':Math.min(100, miter)});
  // Cap the number of dash repetitions a small diagram could request.
  if (!sampleDash) return;
  if (dash.length) {
    line.setAttribute('stroke-dasharray', dash.join(' '));
    line.setAttribute('stroke-dashoffset', phase % (length * 2));
  }
  sample.append(line);
}

export function showGraphics(container, state, viewport) {
  container.replaceChildren();
  if (!state) return;
  const charts = document.createElement('div');
  charts.className = 'graphics-charts';
  axes(charts, state.matrix);
  intersection(charts, state, viewport);
  stroke(charts, state);
  const details = document.createElement('dl');
  details.className = 'graphics-values';
  const dash = state.dash ? vector(state.dash) || 'solid' : 'omitted · ' + state.dashCount + ' entries';
  const rows = [
    ['CTM', vector(state.matrix)],
    ['RGB', vector(state.rgb)],
    ['Width', fmt(state.width)],
    ['Cap / join', caps[state.cap] + ' / ' + joins[state.join]],
    ['Miter limit', fmt(state.miter)],
    ['Dash', dash],
    ['Phase', fmt(state.phase)],
    ['Clip', state.clips ? state.clips.map(c => c.evenOdd ? 'even-odd' : 'nonzero').join(' ∩ ') ||
      'full viewport' : state.clipCount + ' layers · geometry omitted']
  ];
  for (const [key,value] of rows) {
    const term = document.createElement('dt'), data = document.createElement('dd');
    term.textContent = key;
    data.textContent = value;
    details.append(term, data);
  }
  container.append(charts, details);
}
