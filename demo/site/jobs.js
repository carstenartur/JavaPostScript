import {checks} from './profile-check.js';
import {summary,describe} from './job-report.js';
import {sheetView} from './sheet-view.js';
import {textTools} from './text-tools.js';
import {timingView} from './timing-view.js';
import {formView} from './form-view.js';
import {pressView} from './press-view.js';
import {contents} from './contents.js';
import {scanJob} from './job-scan.js';
import {comparisonPanel, isManifest} from './compare-job.js';
import {pageCache} from './page-cache.js';
const $ = id => document.getElementById(id);
const sizes = {A4:[595,842],Letter:[612,792],A3:[842,1191]};
const mobile = matchMedia('(max-width:720px)');
$('tree').open = !mobile.matches;
const tree = contents(number => {
  if (mobile.matches) $('tree').open = $('technical').open = false;
  show(number);
});
const paper = $('paper');
const sheets = sheetView($('sheetView'),show);
const textSearch = textTools($('textTools'),show,paper);
const timings = timingView($('timingView'),show);
const forms = formView($('formView'),show,paper);
const preflight = checks($('profileCheck'),show);
const press = pressView(show,alternate,isolate,()=>({original,current,file}));
const status = $('jobStatus');
const example = new File([`%!PS-Adobe-3.0
%%Title: Field notes
%%Pages: 3
%%EndComments
%%BeginProlog
/ink { .04 .22 .24 setrgbcolor } def
/frame {
  ink 44 720 506 3 rectfill
  44 72 506 1 rectfill
  44 738 43 12 rectfill 95 738 14 12 rectfill
} def
%%EndProlog
%%Page: (Tidal rhythm) 1
frame
ink 44 628 170 12 rectfill 44 600 90 12 rectfill
gsave 298 365 translate
.92 .4 .23 setrgbcolor 0 0 186 0 360 arc fill
ink -230 -174 translate
0 1 11 { 29 mul 0 exch 460 15 rectfill } for
grestore showpage
%%Page: (Shadow study) 2
/ink { .15 setgray } def
frame
ink 44 628 214 12 rectfill 44 600 148 12 rectfill
gsave 298 365 translate
0 1 16 { 18 div setgray 9 rotate -140 -140 280 280 rectfill } for
grestore showpage
%%Page: (Blank reverse) 3
showpage
%%Trailer
%%EOF
`], 'Field notes.ps');

let cache, file, worker, runtime, timer, original, pages, current = 0, last;
let cancelScan, provisional, previewBusy, displayedAnalysis;
const progress = $('scanStatus');
function controls(busy, updateNumber = true) {
  previewBusy = busy;
  tree.update(current,last,busy);
  sheets.select(current,busy);
  textSearch.busy(busy);
  press.select(current,busy);
  preflight.busy(busy);
  forms.select(current,busy);
  timings.select(current,busy);
  $('preview').disabled = busy || !file;
  $('scan').disabled = busy || !file || !!cancelScan;
  $('stop').disabled = !busy && !cancelScan;
  for (const button of $('issues').querySelectorAll('button')) button.disabled = busy;
  $('second').disabled = busy;
  $('compare').disabled = busy || !current || !$('second').files.length || isManifest($('second').files[0]);
  comparison.controls(busy || !current);
  $('remove').disabled = busy || !$('second').files.length;
  $('previous').disabled = busy || current <= 1;
  $('next').disabled = busy || !current || current >= (last ?? 10000);
  $('number').disabled = $('go').disabled = busy || !current;
  if (updateNumber) $('number').value = current || 1;
  $('number').max = last ?? 10000;
  $('total').textContent = last ? '/ ' + last : '';
}

function stop(message, error = false) {
  clearTimeout(timer);
  worker?.terminate();
  worker = null;
  controls(false);
  status.classList.toggle('error', error);
  status.textContent = message;
}

function settings() {
  return {trusted:$('trusted').checked, paper:sizes[$('format').value],
    font:$('font').files[0], fontName:$('fontName').value.trim()};
}

function details() {
  const result = pages?.[current-1] ?? provisional?.[current-1];
  describe(result ?? displayedAnalysis, !!result, isolate);
}

function clearScan() {
  cancelScan?.();
  cancelScan = provisional = undefined;
  progress.hidden = true;
  progress.textContent = '';
  progress.classList.remove('error');
}

function finishScan(result,error) {
  clearScan();
  if (result) {
    pages = result;
    last = result.length;
    summary(pages);
    sheets.load(pages);
    textSearch.load(pages);
    press.load(pages);
    preflight.load(pages);
    forms.load(pages);
    timings.load(pages);
  }
  tree.report(pages,last);
  details();
  // The reader may already be entering a page when the scan finishes.
  controls(previewBusy,false);
  const message = error || 'Scan complete · ' + last + ' pages.';
  const field = previewBusy ? progress : status;
  field.hidden = false;
  field.classList.toggle('error',!!error);
  field.textContent = message;
  if (result && !current && !previewBusy) show(1);
}

function startScan() {
  restore();
  clearScan();
  status.classList.remove('error');
  status.textContent = current ? 'Page ' + current : 'Choose Preview to navigate during the scan.';
  progress.hidden = false;
  progress.textContent = 'Scanning job…';
  let shown = 0;
  try {
    cancelScan = scanJob({...settings(),file},(rows,warnings) => {
      progress.textContent = 'Provisional · ' + rows.length + ' pages processed · ' +
        warnings + ' pages with warnings or errors';
      // A completed scan stays authoritative until its replacement succeeds.
      if (pages) return;
      provisional = rows;
      tree.report(rows);
      if (current > shown && current <= rows.length && !previewBusy) details();
      shown = rows.length;
    },finishScan);
    controls(false);
  } catch (error) {
    finishScan(undefined,error.message);
  }
}

function open(input, auto = false) {
  clearScan();
  displayedAnalysis = undefined;
  cache = pageCache();
  runtime = undefined;
  tree.reset();
  sheets.load();
  textSearch.reset();
  press.load();
  preflight.load();
  forms.load();
  timings.load();
  pages = undefined;
  summary();
  describe();
  file = input;
  current = 0;
  last = undefined;
  original = undefined;
  comparison.reset();
  $('pairTolerance').value='0';
  $('ignoreBoxes').value='';
  $('second').value = '';
  $('alternate').hidden = true;
  paper.hidden = true;
  paper.width = 0;
  $('empty').hidden = false;
  $('filename').textContent = input.name;
  if (!file.size || file.size > 10_000_000) {
    file = undefined;
    stop('Choose a nonempty PS file up to 10 MB.', true);
  } else {
    stop('');
    request({inspect:true, auto});
  }
}

function display(number, {image,analysis}, cached) {
  current = number;
  displayedAnalysis = analysis;
  details();
  if (paper.width !== image.width) paper.width = image.width;
  if (paper.height !== image.height) paper.height = image.height;
  original = image;
  sheets.remember(number,image);
  paper.getContext('2d').putImageData(image, 0, 0);
  paper.setAttribute('aria-label','Output page ' + current);
  $('empty').hidden = true;
  paper.hidden = false;
  status.classList.remove('error');
  status.textContent = 'Page ' + current + ' · ' + image.width + ' × ' + image.height +
    ' pt · 72 dpi' + (cached ? ' · Cached' : '');
  controls(false);
  textSearch.display(number);
}
function show(number) {
  const page = cache.get(number);
  if (!page) return request({number});
  $('alternate').hidden = true;
  display(number,page,true);
}
function restore() {
  if (!original || $('alternate').hidden) return;
  $('alternate').hidden = true;
  paper.getContext('2d').putImageData(original,0,0);
  paper.setAttribute('aria-label','Output page ' + current);
  status.textContent = 'Page ' + current;
  textSearch.display(current);
  forms.select(current,previewBusy);
}
function isolate(operation) {
  if (operation < 0) return restore();
  request({number:current,operation});
}
function alternate(image, label) {
  textSearch.hide();
  forms.hide();
  $('alternate').hidden = false;
  $('mode').textContent = label;
  paper.getContext('2d').putImageData(image,0,0);
  paper.setAttribute('aria-label',label);
  status.textContent = label;
}

function request({number, inspect = false, auto = false, compare = false, operation}) {
  if (!file) return;
  restore();
  // Never reuse a cursor across inputs. Scans and comparisons own a fresh VM.
  if (compare) stop('');
  const fresh = !worker;
  status.classList.remove('error');
  status.textContent = compare ? 'Comparing page ' + number + '…' : inspect ? 'Reading DSC comments…' : 'Rendering page ' + number + '…';
  controls(true);
  try {
    const active = worker ??= new Worker('./job-worker.js',{type:'module'});
    const seconds = $('trusted').checked ? 120 : 15;
    const deadline = () => {
      clearTimeout(timer);
      timer = setTimeout(() => stop('No progress for ' + seconds + ' seconds.', true), seconds * 1000);
    };
    active.onerror = () => {
      if (worker === active) stop('Could not run the preview worker.', true);
    };
    active.onmessage = ({data}) => {
      if (worker !== active) return;
      if (data.pixels) runtime ??= data.runtime;
      if (data.prefetch) {
        cache.put(data.number,new ImageData(data.pixels, data.width, data.height),data.analysis);
        deadline();
        return;
      }
      clearTimeout(timer);
      if (data.error) return stop(data.error, true);
      if (data.outline) {
        tree.set(data.outline,file);
        status.textContent = 'Ready. Choose Preview to run this file.';
        controls(false);
        if (auto) show(1);
        return;
      }
      if (data.missing) {
        if (compare) return stop('No page ' + number + ' in the second file.',true);
        if (number === current + 1) last = current;
        return stop('No page ' + number + '.' + (current ? ' Still showing page ' + current + '.' : ''));
      }
      const image = new ImageData(data.pixels, data.width, data.height);
      if (compare) {
        stop('');
        return alternate(image, 'Page ' + number + ' · ' + data.changed + ' changed pixels');
      }
      if (operation != null) {
        controls(false);
        return alternate(image,'Page ' + number + ' · Paint ' + (operation+1) + ' alone');
      }
      cache.put(data.number,image,data.analysis);
      display(data.number,{image,analysis:data.analysis},false);
    };
    deadline();
    active.postMessage({...settings(), runtime, number, inspect, operation, base:compare ? original.data : undefined,
      lookBehind:!compare && operation == null && number > 1 && !cache.has(number-1),
      analyze:!pages && !compare && operation == null,
      file:compare ? $('second').files[0] : fresh ? file : undefined});
  } catch (error) {
    stop(error.message, true);
  }
}

$('openJob').onclick = () => $('jobFile').click();
$('jobFile').onchange = event => {
  const [input] = event.target.files;
  event.target.value = '';
  if (input) {
    $('trusted').checked = false;
    $('font').value = '';
    open(input);
  }
};
for (const name of ['trusted','format','font','fontName'])
  $(name).onchange = () => { if (file) open(file); };
$('clearFont').onclick = () => {
  $('font').value = '';
  if (file) open(file);
};
$('original').onclick = restore;
const comparison = comparisonPanel(() => ({...settings(),file,runtime}));
$('compare').onclick = () => request({number:current,compare:true});
$('second').onchange = () => { comparison.reset(); restore(); controls(false); };
$('remove').onclick = () => { comparison.reset(); $('second').value = ''; restore(); controls(false); };
$('scan').onclick = startScan;
$('preview').onclick = () => show(current || 1);
$('stop').onclick = () => {
  clearScan();
  tree.report(pages);
  details();
  stop('Stopped. Choose Preview to try again.');
};
$('previous').onclick = () => show(current - 1);
$('next').onclick = () => show(current + 1);
$('navigation').onsubmit = event => {
  event.preventDefault();
  show($('number').valueAsNumber);
};
$('exampleJob').onclick = () => {
  $('font').value = '';
  $('trusted').checked = false;
  open(example,true);
};
$('exampleJob').click();
