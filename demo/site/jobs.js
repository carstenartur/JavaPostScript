import {summary,describe} from './job-report.js';
import {contents} from './contents.js';
const $ = id => document.getElementById(id);
const sizes = {A4:[595,842],Letter:[612,792],A3:[842,1191]};
const mobile = matchMedia('(max-width:720px)');
$('tree').open = !mobile.matches;
const tree = contents(number => {
  if (mobile.matches) $('tree').open = $('technical').open = false;
  show(number);
});
const paper = $('paper');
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

let file, worker, timer, original, pages, current = 0, last;
function controls(busy) {
  tree.update(current,last,busy);
  $('scan').disabled = $('preview').disabled = busy || !file;
  $('stop').disabled = !busy;
  for (const button of $('issues').querySelectorAll('button')) button.disabled = busy;
  $('second').disabled = busy;
  $('compare').disabled = busy || !current || !$('second').files.length;
  $('remove').disabled = busy || !$('second').files.length;
  $('previous').disabled = busy || current <= 1;
  $('next').disabled = busy || !current || current >= (last ?? 10000);
  $('number').disabled = $('go').disabled = busy || !current;
  $('number').value = current || 1;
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

function open(input, auto = false) {
  tree.reset();
  pages = undefined;
  summary();
  describe();
  file = input;
  current = 0;
  last = undefined;
  original = undefined;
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

function show(number) { request({number}); }
function restore() {
  if (!original || $('alternate').hidden) return;
  $('alternate').hidden = true;
  paper.getContext('2d').putImageData(original,0,0);
  paper.setAttribute('aria-label','Output page ' + current);
  status.textContent = 'Page ' + current;
}
function isolate(operation) {
  if (operation < 0) return restore();
  request({number:current,operation});
}
function alternate(image, label) {
  $('alternate').hidden = false;
  $('mode').textContent = label;
  paper.getContext('2d').putImageData(image,0,0);
  paper.setAttribute('aria-label',label);
  status.textContent = label;
}

function request({number, inspect = false, auto = false, scan = false, compare = false, operation}) {
  if (!file) return;
  restore();
  // Never reuse a cursor across inputs. Scans and comparisons own a fresh VM.
  if (scan || compare) stop('');
  const fresh = !worker;
  status.classList.remove('error');
  status.textContent = compare ? 'Comparing page ' + number + '…' : scan ? 'Scanning job…' : inspect ? 'Reading DSC comments…' : 'Rendering page ' + number + '…';
  controls(true);
  try {
    const active = worker ??= new Worker('./job-worker.js',{type:'module'});
    const seconds = scan || $('trusted').checked ? 120 : 15;
    const deadline = () => {
      clearTimeout(timer);
      timer = setTimeout(() => stop('No progress for ' + seconds + ' seconds.', true), seconds * 1000);
    };
    active.onerror = () => {
      if (worker === active) stop('Could not run the preview worker.', true);
    };
    active.onmessage = ({data}) => {
      if (worker !== active) return;
      if (data.progress) {
        deadline();
        status.textContent = 'Scanning… ' + data.progress + ' pages processed.';
        return;
      }
      clearTimeout(timer);
      if (data.error) return stop(data.error, true);
      if (data.report) {
        pages = data.report;
        last = pages.length;
        summary(pages);
        tree.report(pages);
        stop('Scan complete · ' + last + ' pages.');
        if (current && pages[current-1]) describe(pages[current-1],true,isolate);
        else show(1);
        return;
      }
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
      current = data.number;
      describe(pages?.[current-1] ?? data.analysis, !!pages,isolate);
      paper.width = data.width;
      paper.height = data.height;
      original = image;
      paper.getContext('2d').putImageData(image, 0, 0);
      paper.setAttribute('aria-label','Output page ' + current);
      $('empty').hidden = true;
      paper.hidden = false;
      status.textContent = 'Page ' + current + ' · ' + data.width + ' × ' + data.height + ' pt · 72 dpi';
      controls(false);
    };
    deadline();
    active.postMessage({number, inspect, scan, operation, base:compare ? original.data : undefined,
      analyze:!pages && !compare && operation == null, trusted:$('trusted').checked,
      font:$('font').files[0], fontName:$('fontName').value.trim(),
      file:compare ? $('second').files[0] : fresh ? file : undefined, paper:sizes[$('format').value]});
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
$('compare').onclick = () => request({number:current,compare:true});
$('second').onchange = () => { restore(); controls(false); };
$('remove').onclick = () => { $('second').value = ''; restore(); controls(false); };
$('scan').onclick = () => request({scan:true});
$('preview').onclick = () => show(current || 1);
$('stop').onclick = () => stop('Stopped. Choose Preview to try again.');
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
