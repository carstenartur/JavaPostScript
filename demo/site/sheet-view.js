// The shared SheetPlan pairs sides during the scan. No DSC labels or
// inferred recipient names can change the physical order.
const modes = {SIMPLEX:'Simplex', UNSPECIFIED:'Simplex assumed',
  LONG_EDGE:'Duplex · long edge', SHORT_EDGE:'Duplex · short edge'};
function duplex(mode) {
  return mode === 'LONG_EDGE' || mode === 'SHORT_EDGE';
}

export function sheetPairs(pages) {
  const sheets = [];
  for (const page of pages) {
    const {number,back,sides,width,height} = page.sheet;
    if (!back) {
      if (number !== sheets.length + 1) throw Error('Missing sheet');
      sheets.push({number,sides,width,height,front:page});
    } else {
      const current = sheets.at(-1);
      if (!current || current.back || number !== current.number || !duplex(sides)
          || current.sides !== sides || current.width !== width || current.height !== height)
        throw Error('Incompatible back');
      current.back = page;
    }
  }
  return sheets;
}

export function recipientConflicts(pages,input) {
  if (!input.trim()) return [];
  const starts = input.trim().split(/[\s,]+/);
  if (!starts.every(n=>/^[1-9]\d*$/.test(n) && Number(n) <= pages.length)) return null;
  return [...new Set(starts.map(Number))].filter(n => pages[n-1].sheet.back);
}

function element(tag,text) {
  const node = document.createElement(tag);
  if (text) node.textContent = text;
  return node;
}

// Keep four small thumbnails. Drawing the current image never requests an
// additional page from the interpreter or changes the page cache.
function thumbnail(image) {
  const full = element('canvas'), small = element('canvas');
  full.width = image.width;
  full.height = image.height;
  full.getContext('2d').putImageData(image,0,0);
  const scale = 160 / Math.max(image.width,image.height);
  small.width = Math.round(image.width * scale);
  small.height = Math.round(image.height * scale);
  small.getContext('2d').drawImage(full,0,0,small.width,small.height);
  full.width = 0;
  small.setAttribute('aria-hidden','true');
  return small;
}

// A stock-loading plan, indexed by physical sheet. A change cannot split a duplex pair.
export function trayPlan(count,input) {
  const starts=new Map(), slots=[], totals=new Map();
  if (input.trim()) for (const token of input.trim().split(/[ ,]+/)) {
    const match=/^([1-9]\d{0,4})=([1-9]\d{0,3})$/.exec(token);
    if (!match || +match[1]>count || starts.has(+match[1])) return null;
    starts.set(+match[1],+match[2]);
  }
  let tray=0;
  for (let sheet=1;sheet<=count;sheet++) {
    tray=starts.get(sheet)??tray;
    slots.push(tray);
    totals.set(tray,(totals.get(tray)??0)+1);
  }
  return {slots,totals};
}

export function sheetView(host,show) {
  const title = element('summary','Physical sheets');
  const body = element('div'), total = element('p'), label = element('p'), pair = element('div');
  const controls = element('div'), before = element('button','Previous'), after = element('button','Next');
  const reverse = element('button','Turn over'), check = element('label','Recipient start pages');
  const starts = element('input'), note = element('p'), sets = document.getElementById('sets');
  const stock=element('label','Planned trays · sheet=tray');
  const trays=element('input'), stockTotals=element('p');
  trays.placeholder='e.g. 1=2, 3=1';
  trays.maxLength=4000;
  stock.append(trays);
  let plan;
  const thumbs = new Map();
  let pages, sheets, current, busy, pending, blankBacks, whiteBacks;
  pair.className = 'sheet-pair';
  controls.className = 'sheet-turn';
  starts.maxLength = 4000;
  starts.placeholder = 'e.g. 1, 5, 9';
  check.append(starts);
  note.setAttribute('aria-live','polite');
  controls.append(before,reverse,after);
  body.append(total,label,pair,controls,check,note,stock,stockTotals);
  host.replaceChildren(title,body);

  function loadTrays() {
    if (!pages) return;
    plan=trayPlan(sheets.length,trays.value);
    stockTotals.classList.toggle('error',!plan);
    stockTotals.textContent=plan ? 'Per set · '+[...plan.totals].map(([tray,n])=>
      (tray ? 'tray '+tray : 'default tray')+' × '+n).join(' · ')
      : 'Use a distinct starting sheet and tray number for each change.';
    render();
  }
  function totals() {
    if (!pages) return;
    const copies = sets.valueAsNumber;
    const count = sets.validity.valid && Number.isInteger(copies) ? sheets.length * copies : null;
    total.textContent = sheets.length + ' per set' + (count ? ' · ' + count + ' total' : '')
      + ' · ' + blankBacks + ' added blank backs · ' + whiteBacks + ' unmarked back pages per set';
  }
  function warn() {
    if (!pages) return;
    const conflicts = recipientConflicts(pages,starts.value);
    note.classList.toggle('error',conflicts === null || conflicts.length > 0);
    note.textContent = conflicts === null ? 'Use page numbers within this job.'
      : !starts.value.trim() ? 'List first pages to check for shared sheets.'
      : conflicts.length ? 'Recipient starts on a back at page ' + conflicts.join(', ')
      : 'All specified recipients start on a front.';
  }
  function face(page,caption) {
    const button = element('button');
    button.disabled = busy || !page;
    if (page) {
      button.onclick = () => show(page.number);
      if (page.number === current) button.setAttribute('aria-current','page');
      button.append(thumbs.get(page.number) ?? element('span','Preview'));
      caption += ' ' + page.number + (page.coverage.appearance === 'BLANK' ? ' · blank' : '');
    }
    button.append(element('strong',caption));
    return button;
  }
  function render() {
    if (!pages || !host.open) return;
    if (pending) {
      thumbs.delete(pending.number);
      thumbs.set(pending.number,thumbnail(pending.image));
      if (thumbs.size > 4) thumbs.delete(thumbs.keys().next().value);
      pending = undefined;
    }
    const index = (pages[current-1]?.sheet.number ?? 1) - 1;
    const sheet = sheets[index];
    const {front,back,sides,width,height} = sheet;
    label.textContent = 'Sheet ' + sheet.number + ' of ' + sheets.length + ' · ' + modes[sides]
      + ' · ' + Math.round(width) + ' × ' + Math.round(height) + ' pt · '
      + (!plan ? 'invalid tray plan' : plan.slots[index] ? 'planned tray '+plan.slots[index] : 'default tray')
      + (width !== front.width || height !== front.height ? ' · preview viewport differs' : '');
    const rear = face(back,back ? 'Back' : duplex(sides) ? 'Blank back' : 'Unused');
    rear.classList.toggle('sheet-tumble',sides === 'SHORT_EDGE');
    pair.replaceChildren(face(front,'Front'),rear);
    before.disabled = busy || index === 0;
    after.disabled = busy || index === sheets.length-1;
    reverse.disabled = busy || !back;
    before.onclick = () => show(sheets[index-1].front.number);
    after.onclick = () => show(sheets[index+1].front.number);
    reverse.onclick = () => show(current === back.number ? front.number : back.number);
  }
  host.ontoggle = render;
  starts.oninput = warn;
  trays.oninput = loadTrays;
  sets.addEventListener('input',totals);
  return {
    load(result) {
      pages = result?.length && result.every(row=>row.sheet) ? result : undefined;
      host.hidden = !pages;
      if (!pages) {
        thumbs.clear();
        pending = sheets = undefined;
        starts.value = trays.value = '';
        plan=undefined;
        pair.replaceChildren();
        total.textContent = label.textContent = note.textContent = '';
        before.onclick = after.onclick = reverse.onclick = null;
        return;
      }
      sheets = sheetPairs(pages);
      blankBacks = sheets.filter(s=>duplex(s.sides) && !s.back).length;
      whiteBacks = sheets.filter(s=>s.back?.coverage.appearance === 'BLANK').length;
      totals();
      warn();
      loadTrays();
    },
    remember(number,image) { pending = {number,image}; },
    select(number,disabled) {
      current = number;
      busy = disabled;
      render();
    }
  };
}
