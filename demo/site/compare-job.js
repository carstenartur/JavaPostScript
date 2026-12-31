import {manifest,masks,maskPixels} from './compare-job-index.js';

const $ = id => document.getElementById(id);
export const isManifest = file => !!file && /[.]json$/i.test(file.name);

function download(name,type,content) {
  const link = document.createElement('a');
  link.href = URL.createObjectURL(new Blob([content],{type}));
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href),30000);
}

function label([a,b,kind,ambiguous]) {
  return (a || '—') + ' → ' + (b || '—') + ' · ' + kind + (ambiguous ? ' · check pairing' : '');
}

// Only numeric coordinates, alignment enums and locally generated PNGs are exported.
function report(pairs,ignore,selected,preview,tolerance) {
  const rows = pairs.map(([a,b,kind,uncertain]) =>
    '<tr><td>'+(a || '—')+'</td><td>'+(b || '—')+'</td><td>'+kind+'</td><td>'+
      (uncertain ? 'Review' : '')+'</td></tr>').join('');
  return '<!doctype html><meta charset="utf-8"><title>Comparison</title>' +
    '<style>body{font:16px system-ui;margin:2em}table{border-collapse:collapse}' +
    'td,th{border:1px solid #ccc;padding:.4em}img{max-width:48%}</style>' +
    '<h1>Print comparison · 72 dpi</h1><p>Ignored rectangles ' + JSON.stringify(ignore) +
    ' · RGB tolerance '+tolerance+'</p><p>Check tentative pairings and repeated pages. Pixel equality cannot verify recipients.</p>' +
    (preview ? '<h2>'+label(selected)+'</h2>'+preview : '') +
    '<table><tr><th>First</th><th>Second</th><th>Result</th><th>Pairing</th></tr>'+rows+'</table>';
}

export function different(a,b,i,tolerance) {
  return Math.abs(a[i]-b[i])>tolerance || Math.abs(a[i+1]-b[i+1])>tolerance ||
    Math.abs(a[i+2]-b[i+2])>tolerance || a[i+3]!==b[i+3];
}

export function comparisonPanel(settings) {
  const status = $('reviewStatus'), choices = $('pairs'), mode = $('pairMode');
  const first = $('pairFirst'), second = $('pairSecond'), panes = $('pairPanes');
  let disabled = true, task, abort, job, images;
  function controls(value=disabled) {
    disabled = value;
    $('compareJobs').disabled = !!task || disabled || !$('second').files.length;
    $('saveManifest').disabled = !!task || disabled;
    $('cancelReview').hidden = !task;
    choices.disabled = !!task || !job?.changes.length;
    $('pairPrevious').disabled = choices.disabled || choices.selectedIndex <= 0;
    $('pairNext').disabled = choices.disabled || choices.selectedIndex >= choices.length-1;
    $('saveReview').disabled = !!task || !job;
  }
  function reset() {
    task = job = images = undefined;
    abort?.();
    status.textContent = '';
    choices.replaceChildren();
    $('reviewResult').hidden = $('pairDisplay').hidden = true;
    first.width = second.width = 0;
    controls();
  }
  function run(action) {
    const current = task = {};
    controls();
    action(current).catch(error => {
      if (current === task) status.textContent = (job ? 'Alignment available · preview failed. ' : '') + (error.message || 'Comparison failed.');
    }).finally(() => {
      if (current === task) {
        task = undefined;
        controls();
      }
    });
  }
  function execute(current,options,message) {
    return new Promise((resolve,reject) => {
      if (current !== task) return reject(new Error('Cancelled.'));
      status.textContent = message;
      const worker = new Worker('./job-worker.js',{type:'module'});
      let timer, finished = false;
      function finish(error,result) {
        if (finished) return;
        finished = true;
        clearTimeout(timer);
        worker.terminate();
        abort = undefined;
        if (error) reject(new Error(error));
        else resolve(result);
      }
      abort = () => finish('Cancelled.');
      function deadline() {
        clearTimeout(timer);
        timer = setTimeout(() => finish('Comparison timed out.'),options.trusted ? 120000 : 15000);
      }
      worker.onerror = () => finish('Comparison worker failed.');
      worker.onmessage = ({data}) => {
        if (current !== task) return;
        if (data.indexed) {
          status.textContent = message + ' · '+data.indexed;
          deadline();
        } else finish(data.error || (data.missing ? 'Page unavailable.' : null),data);
      };
      deadline();
      try { worker.postMessage(options); } catch (e) { finish(e.message); }
    });
  }
  function draw() {
    if (!images) return;
    const {a,b,w,h} = images;
    const both = mode.value === 'both', split = mode.value === 'split';
    second.parentElement.hidden = !both;
    $('dividerLabel').hidden = !split;
    const cut = Math.round(w * $('pairDivider').valueAsNumber / 100);
    const out = a.slice();
    const tolerance = job.changes[choices.selectedIndex][2]==='CHANGED' ? job.tolerance : 0;
    let count = 0;
    for (let i=0; i<a.length; i+=4) {
      const changed = different(a,b,i,tolerance);
      if (changed) count++;
      if (both) continue;
      if (split) {
        if ((i/4)%w >= cut) {
          out[i]=b[i]; out[i+1]=b[i+1]; out[i+2]=b[i+2]; out[i+3]=b[i+3];
        }
      } else if (changed) {
        out[i]=241; out[i+1]=0; out[i+2]=110;
      } else out[i]=out[i+1]=out[i+2]=128+(a[i]+a[i+1]+a[i+2])/6;
    }
    $('pairLabel').textContent = count+' changed pixels · excluded regions and absent pages are white';
    panes.dataset.zoom = $('pairZoom').value;
    panes.style.setProperty('--double',2*w+'px');
    function put(canvas,data) {
      if (canvas.width!==w || canvas.height!==h) { canvas.width=w; canvas.height=h; }
      canvas.getContext('2d').putImageData(new ImageData(data,w,h),0,0);
    }
    put(first,out);
    if (both) put(second,b);
  }
  for (const [a,b] of [[first,second],[second,first]]) {
    a.parentElement.onscroll = () => {
      if (mode.value==='both') {
        b.parentElement.scrollLeft = a.parentElement.scrollLeft;
        b.parentElement.scrollTop = a.parentElement.scrollTop;
      }
    };
  }
  async function renderPair(current,{base,other,ignore},[left,right]) {
    const [w,h] = base.paper;
    const page = async (file,number) => {
      if (!number) return new Uint8ClampedArray(4*w*h).fill(255);
      const {pixels} = await execute(current,{...base,file,number},'Rendering aligned page '+number);
      return maskPixels(pixels,w,ignore);
    };
    const a=await page(base.file,left), b=await page(other,right);
    return {a,b,w,h};
  }
  async function show(current) {
    const {changes,other,summary} = job;
    status.textContent = summary;
    if (isManifest(other) || !changes.length) return;
    images=undefined;
    $('pairDisplay').hidden=true;
    const rendered=await renderPair(current,job,changes[choices.selectedIndex]);
    if (current !== task) return;
    images = rendered;
    $('pairDisplay').hidden = false;
    status.textContent = summary;
    draw();
  }
  async function compare(current,save) {
    const base=settings(), [width,height]=base.paper;
    const ignore=masks($('ignoreBoxes').value,width,height);
    const other=save ? undefined : $('second').files[0];
    const tolerance=$('pairTolerance').valueAsNumber;
    if (!$('pairTolerance').checkValidity()) throw new Error('Choose an integer tolerance from 0 to 255.');
    if (tolerance && (save || isManifest(other))) throw new Error('Fingerprints require zero tolerance.');
    let right;
    if (isManifest(other)) {
      if (other.size>1000000) throw new Error('Manifest exceeds 1 MB.');
      right=manifest(JSON.parse(await other.text()),width,height,ignore);
    }
    const result=await execute(current,{...base,indexJob:{ignore,right}},'Reading first job');
    if (save) {
      download('comparison.ps.json','application/json',JSON.stringify(result.index));
      status.textContent = 'Saved fingerprints for '+result.index.sha256.length+' pages.';
      return;
    }
    const {pairs} = right ? result : await execute(current,{
      ...base,file:other,indexJob:{ignore,left:result.index.sha256}
    },'Reading second job');
    if (current !== task) return;
    if (tolerance && pairs.filter(pair=>pair[2]==='CHANGED').length>128)
      throw new Error('Tolerance requires up to 128 changed pairs. Use zero for exact comparison of larger changes.');
    let accepted=0;
    if (tolerance) for (const pair of pairs) {
      if (pair[2]!=='CHANGED') continue;
      const {a,b}=await renderPair(current,{base,other,ignore},pair);
      if (current!==task) return;
      let i=0;
      while (i<a.length && !different(a,b,i,tolerance)) i+=4;
      if (i===a.length) { pair[2]='WITHIN_TOLERANCE'; accepted++; }
    }
    const changes=pairs.filter(row => row[2]!=='SAME' && row[2]!=='WITHIN_TOLERANCE');
    const summary=changes.length+' differences · '+(pairs.length-changes.length)+' matched pages'+
      (ignore.length ? ' · '+ignore.length+' masked areas' : '') +
      (tolerance ? ' · '+accepted+' within tolerance '+tolerance : '') +
      (right ? ' · fingerprints only' : '') +
      (pairs.some(row => row[3]) ? ' · check tentative pairings' : '');
    job = {pairs,changes,base,other,ignore,summary,tolerance};
    choices.replaceChildren(...changes.map(row => new Option(label(row))));
    $('reviewResult').hidden = false;
    await show(current);
  }
  $('pairTolerance').oninput = $('ignoreBoxes').oninput = reset;
  $('cancelReview').onclick = () => { reset(); status.textContent='Cancelled.'; };
  $('compareJobs').onclick = () => { reset(); run(current => compare(current,false)); };
  $('saveManifest').onclick = () => { reset(); run(current => compare(current,true)); };
  $('saveReview').onclick = () => {
    const snapshot = images ? [first,second].filter(canvas=>!canvas.parentElement.hidden)
      .map(canvas=>'<img alt="Selected comparison" src="'+canvas.toDataURL()+'">').join('') : '';
    download('comparison.html','text/html',report(job.pairs,job.ignore,job.changes[choices.selectedIndex],snapshot,job.tolerance));
  };
  mode.onchange = $('pairZoom').onchange = $('pairDivider').oninput = draw;
  choices.onchange = () => run(show);
  $('pairPrevious').onclick = () => { choices.selectedIndex--; run(show); };
  $('pairNext').onclick = () => { choices.selectedIndex++; run(show); };
  return {controls,reset};
}
