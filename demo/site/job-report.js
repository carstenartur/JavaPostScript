const $ = id => document.getElementById(id);
const appearance = {COLOR:'Color', GRAY:'Gray', BLANK:'Blank'};
const ratio = value => value > 0 && value < .0001 ? '<0.01%' : (100*value).toFixed(2) + '%';
// Integer microeuros keep fractional cent rates exact over all sets.
// Round only the final invoice total, with a half cent rounding up.
export function money(micros) {
  const cents = (micros + 5000n) / 10000n;
  return '€' + (cents / 100n).toLocaleString('en-IE') + '.' + String(cents % 100n).padStart(2,'0');
}
const entries = (element, rows) => {
  element.replaceChildren();
  for (const [label,value] of rows) {
    const key = document.createElement('dt');
    const text = document.createElement('dd');
    key.textContent = label;
    text.textContent = value;
    element.append(key,text);
  }
};

export function describe(page, scanned, isolate) {
  $('pageDetails').hidden = !page;
  if (!page) {
    for (const id of ['pageStats','issues','plates','side']) $(id).replaceChildren();
    return;
  }
  const {coverage, resources:r} = page;
  $('side').textContent = 'Page ' + page.number + ' · ' + appearance[coverage.appearance];
  const structured = scanned ? [
    ['Text runs',r.textRuns],['Reported fonts',r.fonts.join(', ') || '—'],
    ['Interpreter', (page.interpretationNanos/1e6).toFixed(1)+' ms']
  ] : [['Text and fonts','Scan job']];
  entries($('pageStats'),[
    ['Marked area',ratio(coverage.marked)],['Visible color',ratio(coverage.colored)],
    ['Paths / gradients',r.paths+' / '+r.gradients],['Images',r.images+' · '+r.imagePixels+' px'],
    ...structured, ['Raster', (page.rasterNanos/1e6).toFixed(1)+' ms']
  ]);
  entries($('plates'),Object.entries(coverage.plates).map(([name,value]) => [name,ratio(value)]));
  const issues = $('issues');
  issues.replaceChildren();
  if (!page.findings.length) issues.textContent = 'No findings in these checks.';
  for (const finding of page.findings) {
    const line = document.createElement('button');
    line.onclick = () => isolate(finding.operation);
    line.title = finding.operation < 0 ? 'Show the full page' : 'Show this paint alone';
    const kind = document.createElement('b');
    kind.textContent = finding.severity + (finding.operation < 0 ? '' : ' · Paint ' + (finding.operation + 1));
    line.append(kind,document.createElement('br'),finding.message);
    issues.append(line);
  }
}

export function summary(pages) {
  $('report').hidden = !pages;
  const form = $('rates');
  if (!pages) {
    form.oninput = null;
    for (const id of ['distribution','warnings','estimate','coverage']) $(id).replaceChildren();
    return;
  }
  const counts = {COLOR:0,GRAY:0,BLANK:0};
  const coverage = new Map();
  let warnings = 0;
  for (const page of pages) {
    counts[page.coverage.appearance]++;
    for (const [name,value] of Object.entries(page.coverage.plates))
      coverage.set(name,(coverage.get(name) || 0) + value);
    if (page.findings.some(f => f.severity !== 'INFO')) warnings++;
  }
  entries($('coverage'),[...coverage].map(([name,value]) => [name,ratio(value/pages.length)]));
  $('distribution').textContent = counts.COLOR+' color · '+counts.GRAY+' gray · '+counts.BLANK+' blank';
  $('warnings').textContent = warnings + ' pages with warnings or errors';
  function price() {
    if (!form.checkValidity() || !Number.isInteger($('sets').valueAsNumber)) {
      $('estimate').textContent = 'Enter both rates (up to six decimal places) and a whole number of sets.';
      return;
    }
    const copies = BigInt($('sets').valueAsNumber);
    const mono = BigInt(Math.round($('mono').valueAsNumber * 1e6));
    const color = BigInt(Math.round($('color').valueAsNumber * 1e6));
    const amount = copies * (mono*BigInt(counts.GRAY) + color*BigInt(counts.COLOR));
    $('estimate').textContent = money(amount)+' · All gray '+money(copies*mono*BigInt(counts.GRAY + counts.COLOR));
  }
  form.oninput = price;
  form.onsubmit = e => e.preventDefault();
  price();
}
