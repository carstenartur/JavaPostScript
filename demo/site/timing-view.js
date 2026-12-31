// Retain numeric measurements only. No raster, source or text in the baseline.
export function timings(pages) {
  const values=pages.map(({number,interpretationNanos,rasterNanos})=>({
    number,interpretationNanos,rasterNanos,total:interpretationNanos+rasterNanos
  }));
  const sorted=values.map(row=>row.total).sort((a,b)=>a-b);
  const p=q=>sorted[Math.ceil(q*sorted.length)-1] ?? 0;
  return {values,p50:p(.5),p95:p(.95),maximum:p(1),
    interpretation:values.reduce((sum,row)=>sum+row.interpretationNanos,0),
    raster:values.reduce((sum,row)=>sum+row.rasterNanos,0)};
}

const fmt=new Intl.NumberFormat('en-US',{maximumFractionDigits:3}).format;
const ms=nanos=>fmt(nanos/1e6)+' ms';
const delta=nanos=>(nanos>0 ? '+' : '')+ms(nanos);
function node(tag,text) {
  const el=document.createElement(tag);
  if (text) el.textContent=text;
  return el;
}

export function timingView(host,show) {
  let data, baseline, current, busy=false, start=0, ordered=[];
  const title=node('summary','Page performance'), summary=node('p'), selected=node('p');
  const pin=node('button','Pin scan'), clear=node('button','Discard scan'), note=node('p');
  const controls=node('div'), mode=node('select'), list=node('div'), pager=node('div');
  mode.id='timingSort';
  mode.setAttribute('aria-label','Order page measurements');
  for (const [value,name] of [['total','Most total time'],['rasterNanos','Most raster time'],
      ['interpretationNanos','Most interpretation time'],['number','Page order'],['change','Largest slowdown']])
    mode.add(new Option(name,value));
  const before=node('button','Earlier'), after=node('button','Later'), range=node('span');
  pager.append(before,range,after);
  list.id='timingRows';
  controls.append(pin,clear);
  const legend=node('p','Teal shows interpretation, gold shows raster time. Local scan timings include analysis overhead and can vary between runs.');
  host.replaceChildren(title,summary,selected,legend,controls,note,mode,list,pager);

  function difference(row) {
    const other=baseline?.values[row.number-1];
    return other ? row.total-other.total : undefined;
  }
  function select(number,waiting) {
    current=number;
    busy=waiting;
    const row=data?.values[number-1];
    selected.textContent=row ? 'Page '+number+' · '+ms(row.interpretationNanos)+' interpretation · '+
      ms(row.rasterNanos)+' raster' : '';
    for (const button of list.children) {
      button.disabled=busy;
      if (+button.dataset.page===current) button.setAttribute('aria-current','page');
      else button.removeAttribute('aria-current');
    }
  }
  function draw() {
    list.replaceChildren();
    if (!host.open || !data) return;
    const end=Math.min(start+8,ordered.length);
    for (const row of ordered.slice(start,end)) {
      const diff=difference(row);
      const button=node('button','Page '+row.number+' · '+ms(row.total)+
        (diff==null ? '' : ' · '+delta(diff)));
      button.dataset.page=row.number;
      button.onclick=()=>show(row.number);
      const canvas=node('canvas');
      canvas.width=480;
      canvas.height=10;
      canvas.setAttribute('aria-hidden','true');
      const context=canvas.getContext('2d'), scale=canvas.width/(data.maximum || 1);
      context.fillStyle='#00756e';
      context.fillRect(0,0,row.interpretationNanos*scale,10);
      context.fillStyle='#cd8b0a';
      context.fillRect(row.interpretationNanos*scale,0,row.rasterNanos*scale,10);
      button.append(canvas);
      list.append(button);
    }
    pager.hidden=ordered.length<=8;
    before.disabled=start===0;
    after.disabled=end===ordered.length;
    range.textContent=(start+1)+'–'+end+' of '+ordered.length;
    select(current,busy);
  }
  function order() {
    if (!data) return;
    start=0;
    pin.disabled=!!baseline;
    clear.hidden=!baseline;
    mode.querySelector('[value=change]').disabled=!baseline;
    if (!baseline && mode.value==='change') mode.value='total';
    const value=row=>mode.value==='change' ? difference(row) ?? -Infinity : row[mode.value];
    ordered=[...data.values];
    if (mode.value!=='number') ordered.sort((a,b)=>value(b)-value(a) || a.number-b.number);
    note.textContent=baseline ?
      'Compared by page number with '+baseline.values.length+' pinned pages · '+
      delta(data.interpretation+data.raster-baseline.interpretation-baseline.raster)+' overall. Check page order and paper settings.' :
      'Pin these measurements in this tab, then scan again to compare.';
    draw();
  }
  function load(pages) {
    host.hidden=!pages?.length;
    if (host.hidden) {
      data=undefined;
      ordered=[];
      list.replaceChildren();
      host.open=false;
      return;
    }
    data=timings(pages);
    summary.textContent=ms(data.interpretation)+' interpretation · '+ms(data.raster)+' raster · '+
      ms(data.p50)+' median · '+ms(data.p95)+' 95th percentile per page';
    order();
  }
  before.onclick=()=>{ start-=8; draw(); };
  after.onclick=()=>{ start+=8; draw(); };
  pin.onclick=()=>{ baseline=data; order(); };
  clear.onclick=()=>{ baseline=undefined; order(); };
  host.ontoggle=draw;
  mode.onchange=order;
  return {load,select};
}
