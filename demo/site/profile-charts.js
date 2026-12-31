// Aggregate each path exactly once. Self values partition the replay even in
// recursive calls. Children are positioned in first-visit order.
export function flamePaths(report,time=false) {
  const paths=(report.paths ?? []).map(([parent,procedure,work,nanos])=>{
    const body=report.procedures[procedure];
    return {parent,name:body?.name ?? 'Program',offset:body?.offset ?? -1,
      self:time ? nanos : work,total:time ? nanos : work,depth:0,start:0,next:0};
  });
  for (let i=paths.length-1;i>0;i--) paths[paths[i].parent].total+=paths[i].total;
  for (let i=1;i<paths.length;i++) {
    const path=paths[i], parent=paths[path.parent];
    path.start=path.next=parent.next;
    path.depth=parent.depth+1;
    parent.next+=path.total;
  }
  return paths;
}

function node(tag,id) {
  const n=document.createElement(tag);
  if (id) n.id=id;
  return n;
}
const fmt=new Intl.NumberFormat('en-US',{maximumFractionDigits:4}).format;
const units=(value,time)=>time ? fmt(value/1e6)+' ms' : fmt(value)+' work units';

export function profileCharts(reveal) {
  const host=node('details','profileCharts'), title=node('summary');
  title.textContent='Flame graph, memory timeline & object heatmap';
  const tools=node('div'), mode=node('select','profileChartMode'), info=node('p','profileChartInfo');
  const box=node('div'), canvas=node('canvas','profileChart'), context=canvas.getContext('2d');
  box.append(canvas);
  canvas.setAttribute('role','img');
  tools.className='tools';
  mode.setAttribute('aria-label','Profile chart');
  for (const [value,name] of [['work','Flame graph · work'],['time','Flame graph · time'],
      ['vm','VM timeline'],['object','Object heatmap']]) mode.add(new Option(name,value));
  const target=node('select','profileChartTarget'), jump=node('button','profileChartJump');
  target.setAttribute('aria-label','Chart location');
  jump.type='button';
  jump.textContent='Show source';
  tools.append(mode,target,jump);
  host.append(title,tools,box,info);
  let snapshot, hits=[];
  function prepare(height) {
    canvas.width=760;
    canvas.height=height;
    context.font='14px system-ui';
    context.textBaseline='middle';
    canvas.setAttribute('aria-label',mode.selectedOptions[0].textContent);
  }
  function mark(x,y,w,h,offset,label) {
    hits.push({x,y,w,h,offset,label});
    target.add(new Option(label));
  }
  function flame(report) {
    const time=mode.value==='time';
    const paths=flamePaths(report,time);
    const depth=paths.reduce((max,item)=>Math.max(max,item.depth),0);
    prepare(30*(depth+1));
    if (!paths[0]?.total) return 'No measured '+(time ? 'time' : 'work')+' at this step.';
    const scale=canvas.width/paths[0].total;
    for (const {start,total,self,name,depth,offset} of paths) {
      const x=start*scale, y=canvas.height-30*(depth+1), w=total*scale;
      mark(x,y,w,30,offset,name+' · '+units(total,time)+' total · '+units(self,time)+' self');
      context.fillStyle=['#a2dbd0','#fbd29c','#f0aba2','#d3c7f7'][depth%4];
      context.fillRect(x,y,Math.max(0.5,w-1),29);
      if (w<34) continue;
      context.save();
      context.beginPath();
      context.rect(x,y,w-1,29);
      context.clip();
      context.fillStyle='#192e36';
      context.fillText(name+' · '+units(total,time),x+6,y+15);
      context.restore();
    }
    return 'Width shows the total including child calls. The program is at the bottom. Choose a call path to see its self cost.'+
      (report.pathsTruncated ? ' Further paths are folded into their nearest captured parent.' : '');
  }
  function memory(report) {
    const points=report.timeline ?? [];
    prepare(180);
    if (!points.length) return 'No VM samples at this step.';
    const x=work=>6+work*748/Math.max(1,report.work), y=vm=>148-vm*140/Math.max(1,report.peakVm);
    context.strokeStyle='#006759';
    context.lineWidth=2;
    context.beginPath();
    for (const [work,vm] of points) context.lineTo(x(work),y(vm));
    context.stroke();
    context.fillStyle='#205250';
    for (const [i,[work,vm,offset]] of points.entries()) {
      context.fillRect(x(work)-2,y(vm)-2,4,4);
      const left=i ? (x(points[i-1][0])+x(work))/2 : 0;
      const right=i+1<points.length ? (x(points[i+1][0])+x(work))/2 : 760;
      mark(left,0,right-left,180,offset,fmt(vm)+' VM at '+fmt(work)+' work units');
    }
    context.fillText('0 work',6,166);
    context.textAlign='right';
    context.fillText(fmt(report.work)+' work',754,166);
    return points.length+' samples of logical VM usage over cumulative work. Peaks between samples may be missed. Exact peak '+fmt(report.peakVm)+' VM.';
  }
  function objects(report,{width,height,x,y}) {
    prepare(330);
    const costs=new Map(report.lines.map(row=>[row.line,row.work]));
    const items=report.objects ?? [];
    if (!items.length) return 'Enable drawing tracing and profile a program with paths or images.';
    const scale=Math.min(750/width,320/height), left=(760-width*scale)/2, top=(330-height*scale)/2;
    context.strokeStyle='#99aaa6';
    context.strokeRect(left,top,width*scale,height*scale);
    const maximum=items.reduce((max,item)=>Math.max(max,costs.get(item[6]) ?? 0),1);
    for (const [n,offset,a,b,c,d,line] of items) {
      const cost=costs.get(line);
      if (cost===undefined || !line || a>x+width || c<x || b>y+height || d<y) continue;
      const px=left+(Math.max(a,x)-x)*scale, py=top+(y+height-Math.min(d,y+height))*scale;
      const w=Math.max(2,left+(Math.min(c,x+width)-x)*scale-px);
      const h=Math.max(2,top+(y+height-Math.max(b,y))*scale-py);
      context.fillStyle='hsla('+Math.round(175*(1-cost/maximum))+',76%,44%,0.58)';
      context.fillRect(px,py,w,h);
      mark(px,py,w,h,offset,'Drawing '+n+' · L'+line+' · '+units(cost,false)+' on this line');
    }
    return hits.length+' of '+report.drawings+' drawings mapped. Red means higher work on the source line, shared by all its drawings. Boxes approximate paths and images before clipping and stroke expansion.';
  }
  function select(index) {
    target.selectedIndex=index;
    jump.disabled=!(hits[index]?.offset>=0);
    if (!jump.disabled) jump.title=hits[index].label;
    else jump.removeAttribute('title');
  }
  function render() {
    hits=[];
    target.replaceChildren();
    canvas.hidden=true;
    if (!host.open || !snapshot) return;
    const {report,viewport}=snapshot;
    info.textContent=mode.value==='object' ? objects(report,viewport) :
      mode.value==='vm' ? memory(report) : flame(report);
    canvas.hidden=target.hidden=jump.hidden=!hits.length;
    select(Math.max(0,hits.findIndex(hit=>hit.offset>=0)));
  }
  canvas.onclick=event=>{
    const rect=canvas.getBoundingClientRect();
    const x=(event.clientX-rect.left)*canvas.width/rect.width;
    const y=(event.clientY-rect.top)*canvas.height/rect.height;
    const index=hits.findLastIndex(hit=>x>=hit.x && x<hit.x+hit.w && y>=hit.y && y<hit.y+hit.h);
    if (index!==-1) select(index);
  };
  target.onchange=()=>select(target.selectedIndex);
  jump.onclick=()=>reveal(hits[target.selectedIndex].offset);
  host.ontoggle=mode.onchange=render;
  return {host,update(value) { snapshot=value; render(); }};
}
