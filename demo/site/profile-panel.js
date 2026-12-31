import {profileCharts} from './profile-charts.js';
// Opt-in replay results. Keep only the current measurements, never the source or SVG.
const format = new Intl.NumberFormat('en-US').format;
const ms = nanos => nanos > 0 && nanos < 1000 ? '<0.001' : format(nanos / 1e6);
const pageSize = 8;

function node(tag, text = '', id = '') {
  const item = document.createElement(tag);
  if (text) item.textContent = text;
  if (id) item.id = id;
  return item;
}

function action(text, run, id) {
  const item = node('button', text, id);
  item.type = 'button';
  item.onclick = run;
  return item;
}

function download(snapshot) {
  const data = new Blob([JSON.stringify(snapshot, null, 2)], {type:'application/json'});
  const link = node('a');
  link.href = URL.createObjectURL(data);
  link.download = 'postscript-profile.json';
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 1000);
}

function metric(name, value, limit) {
  const box = node('div');
  const label = node('dt', name);
  const number = node('dd', format(value));
  box.append(label, number);
  if (Number.isFinite(limit)) number.append(' / ' + format(limit));
  if (limit > 0) {
    const bar = node('progress');
    bar.setAttribute('aria-label', name);
    bar.max = limit;
    bar.value = value;
    number.append(bar);
  }
  return box;
}

// Replays can touch thousands of lines. Only mount the requested page.
function list(id, title, control, headings, cells, empty) {
  let records = [], page = 0;
  const panel = node('div');
  const tools = node('div');
  tools.className = 'tools';
  tools.append(node('h3', title), control);
  const table = node('table', '', id);
  table.setAttribute('aria-label', title);
  const row = table.createTHead().insertRow();
  for (const heading of headings) {
    const th = node('th', heading);
    th.scope = 'col';
    row.append(th);
  }
  const body = table.createTBody();
  const back = action('Previous', () => draw(page - 1));
  const next = action('Next', () => draw(page + 1));
  const range = node('span');
  const pager = node('div');
  pager.className = 'tools';
  pager.setAttribute('role','group');
  pager.setAttribute('aria-label', title + ' pages');
  pager.append(back, range, next);
  panel.append(tools, table, pager);
  function draw(target) {
    const total = records.length;
    page = Math.max(0, Math.min(target, Math.ceil(total / pageSize) - 1));
    const first = page * pageSize, end = Math.min(total, first + pageSize);
    body.replaceChildren();
    for (let i = first; i < end; i++) {
      const row = body.insertRow();
      for (const cell of cells(records[i])) row.insertCell().append(cell);
    }
    table.hidden = !total;
    back.hidden = next.hidden = total <= pageSize;
    back.disabled = !first;
    next.disabled = end === total;
    range.textContent = total ? (first + 1) + '–' + end + ' of ' + format(total) : empty;
  }
  return {panel, set(items, reset = false) {
    records = items;
    draw(reset ? 0 : page);
  }};
}

export function profilePanel(container, reveal) {
  let snapshot;
  const panel = node('section', '', 'profileReport');
  const header = node('h2','Execution profile');
  header.append(action('Export JSON', () => download(snapshot), 'profileExport'));
  const summary = node('p');
  const memory = node('dl', '', 'profileMemory');
  const notice = node('p', 'Some details were omitted at the profile limit.', 'profileLimit');
  const sort = node('select', '', 'profileSort');
  sort.setAttribute('aria-label','Order lines by highest value');
  for (const [key,label] of [['work','Most work'],['elapsedNanos','Most time'],['hits','Most visits'],['growth','Most VM added'],['released','Most VM released']])
    sort.add(new Option(label,key));
  const filter = node('input', '', 'profileFilter');
  filter.type = 'search';
  filter.placeholder = 'Filter resources';
  filter.setAttribute('aria-label',filter.placeholder);

  function jump({offset,line}) {
    if (offset < 0 || !line) return 'Generated';
    const button = action('L' + line, () => reveal(offset));
    button.title = 'Show line ' + line + ' in the editor';
    return button;
  }
  const lines = list('profileLines','Source lines',sort,['Line','Hits','Work','ms','VM +','VM −'],
    item => [jump(item),format(item.hits),format(item.work),ms(item.elapsedNanos),format(item.growth),format(item.released)],
    'No instructions yet');
  function hotspots(id, title, field) {
    const select = node('select', '', id + 'Sort');
    select.setAttribute('aria-label','Order ' + field);
    for (const [key,label] of [['selfWork','Most self work'],['inclusiveWork','Most total work'],
      ['selfNanos','Most self time'],['inclusiveNanos','Most total time'],['calls','Most calls']])
      select.add(new Option(label,key));
    const result = list(id,title,select,['Name','Calls','Self work','Total work','Self ms','Total ms'],item => {
      const label = node('div');
      label.append(node('bdi',item.name),node('br'),jump(item));
      return [label,format(item.calls),format(item.selfWork),format(item.inclusiveWork),
        ms(item.selfNanos),ms(item.inclusiveNanos)];
    }, 'No ' + field + ' yet');
    result.update = reset => {
      const key = select.value;
      result.set([...snapshot.report[field]].sort((a,b) => b[key] - a[key] || a.offset - b.offset), reset);
    };
    select.onchange = () => snapshot && result.update(true);
    return result;
  }
  const procedures = hotspots('profileProcedures','Procedure bodies','procedures');
  const operators = hotspots('profileOperators','Operators','operators');
  const resources = list('profileResources','Resources',filter,['First','Resource','Uses'],item => {
    const label = node('span',item.kind + ' · ');
    label.append(node('bdi',item.name));
    if (item.resolved && item.resolved !== item.name) {
      const replacement = node('b',' → ');
      replacement.append(node('bdi',item.resolved));
      label.append(replacement);
    }
    return [jump(item),label,format(item.count)];
  }, 'No matching resources');
  const tables = node('div');
  tables.className = 'profileTables';
  tables.append(lines.panel,resources.panel,procedures.panel,operators.panel);
  const note = node('p','Work counts interpreter budget units. VM values model memory at instruction boundaries. '
    + 'VM + and VM − sum increases and releases, including restores. Cache sizes are estimates. '
    + 'Times include replay overhead and can round to zero. Total includes nested procedure calls. '
    + 'Use Self for the work done directly in each body or operator.');
  const hint = node('p','Choose a line to show it in the editor. Resource counts include requests. '
    + 'An arrow shows the resolved name. JSON includes procedure names, resource names and line data.');
  const charts=profileCharts(reveal);
  panel.append(header,summary,memory,note,notice,charts.host,tables,hint);
  container.append(panel);

  function order(reset) {
    const key = sort.value;
    lines.set([...snapshot.report.lines].sort((a,b) => b[key] - a[key] || a.line - b.line),reset);
  }
  function search(reset) {
    const query = filter.value.trim().toLowerCase();
    const items = snapshot.report.resources;
    resources.set(query ? items.filter(item =>
      [item.kind,item.name,item.resolved].some(text => text?.toLowerCase().includes(query))) : items,reset);
  }
  sort.onchange = () => snapshot && order(true);
  filter.oninput = () => snapshot && search(true);

  function clear() {
    panel.hidden = true;
    snapshot = undefined;
    charts.update();
    summary.textContent = filter.value = '';
    memory.replaceChildren();
    lines.set([]);
    resources.set([]);
    procedures.set([]);
    operators.set([]);
  }
  function update({engine,step,complete,viewport,report}) {
    snapshot = {version:1,engine,step,complete,viewport,report};
    summary.textContent = (complete ? 'Complete' : 'Partial replay') + ' · Step ' + format(step) +
      ' · ' + ms(report.elapsedNanos) + ' ms profiled' +
      ' · ' + format(report.drawings) + (report.drawings === 1 ? ' drawing' : ' drawings') +
      ' · ' + format(report.svgBytes) + ' SVG bytes';
    const peak = metric('Peak VM', report.peakVm);
    if (report.peakOffset >= 0) {
      const offset = report.peakOffset;
      peak.lastChild.append(action('Show peak', () => reveal(offset),'profilePeak'));
    }
    memory.replaceChildren(
      metric('Work',report.work,report.budget),
      metric('Total VM',report.localVm + report.globalVm,report.vmLimit),
      metric('Local VM',report.localVm,report.localLimit),
      metric('Global VM',report.globalVm,report.globalLimit),
      peak,
      metric('Peak operands',report.peakStack),
      metric('Glyph cache · bytes',report.glyphBytes,report.glyphLimit),
      metric('Path cache · bytes',report.pathBytes,report.pathLimit));
    notice.hidden = !report.truncated;
    charts.update(snapshot);
    order(false);
    search(false);
    procedures.update(false);
    operators.update(false);
    panel.hidden = false;
  }
  clear();
  return {update, clear};
}
