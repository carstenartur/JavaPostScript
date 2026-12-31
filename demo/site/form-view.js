// The scan streams an updated summary of just the affected family with
// each page. Wait for the trailer and use each family's last snapshot.
export function layoutFamilies(pages) {
  const layouts=new Map(), alerts=new Map();
  let unclassified=0;
  for (const {number,forms} of pages) {
    if (!forms?.family) { unclassified++; continue; }
    const group=layouts.get(forms.family) ?? {pages:[]};
    group.pages.push(number);
    group.regions=forms.regions;
    group.outliers=forms.outliers;
    layouts.set(forms.family,group);
  }
  let recurring=0;
  for (const group of layouts.values()) {
    if (group.pages.length<2) continue;
    recurring++;
    for (const [tile,number] of group.outliers) {
      if (!alerts.has(number)) alerts.set(number,new Set());
      alerts.get(number).add(tile);
    }
  }
  if (recurring) {
    for (const group of layouts.values())
      if (group.pages.length===1) alerts.set(group.pages[0],new Set());
  }
  return {layouts,alerts,recurring,unclassified};
}

function node(tag,text) {
  const item=document.createElement(tag);
  if (text) item.textContent=text;
  return item;
}

export function formView(host,show,paper) {
  const layer=node('canvas');
  layer.id='formHighlight';
  layer.hidden=true;
  layer.setAttribute('aria-hidden','true');
  paper.after(layer);
  const title=node('summary','Recurring forms'), summary=node('p'), info=node('p');
  const field=node('label','Jump to layout'), family=node('select');
  family.id='formFamily';
  field.append(family);
  const tabs=node('div'), previous=node('button','Previous in layout'), next=node('button','Next in layout');
  tabs.append(previous,next);
  const review=node('label','Review one-off changes'), alerts=node('select');
  alerts.id='formAlerts';
  review.append(alerts);
  const key=node('label','Preview overlay'), mode=node('select');
  mode.id='formMode';
  for (const [id,label] of [['all','All areas'],['F','Fixed only'],['V','Variable only'],
                             ['rare','Unusual only'],['none','Off']])
    mode.add(new Option(label,id));
  key.append(mode);
  const legend=node('p');
  legend.append(node('span','Fixed'),node('span','Variable'),node('span','Unusual'));
  const note=node('p','Estimates on a 12 × 16 grid. Review isolated changes and unique layouts before drawing conclusions.');
  host.replaceChildren(title,summary,field,info,tabs,review,key,legend,note);
  let rows=[], current=0, busy=false, data=layoutFamilies([]);

  function hide() { layer.hidden=true; }
  function draw() {
    hide();
    const group=data.layouts.get(rows[current-1]?.forms?.family);
    if (!host.open || host.hidden || paper.hidden || busy || mode.value==='none' ||
        document.getElementById('alternate')?.hidden===false || !group || group.pages.length<2) return;
    layer.width=paper.width;
    layer.height=paper.height;
    const context=layer.getContext('2d');
    const oneOff=data.alerts.get(current);
    const x=i=>Math.ceil(i*paper.width/12), y=i=>Math.ceil(i*paper.height/16);
    for (let tile=0;tile<group.regions.length;tile++) {
      const area=group.regions[tile], unusual=oneOff?.has(tile);
      if (area==='.' || mode.value==='rare' && !unusual ||
          (mode.value==='F' || mode.value==='V') && area!==mode.value) continue;
      const col=tile%12, row=Math.floor(tile/12);
      const left=x(col), top=y(row), w=x(col+1)-left, h=y(row+1)-top;
      context.fillStyle=unusual ? '#ce155948' : area==='F' ? '#00756e40' : '#d384003f';
      context.fillRect(left,top,w,h);
      if (unusual) {
        context.strokeStyle='#a60040';
        context.lineWidth=2;
        context.strokeRect(left+1,top+1,w-2,h-2);
      }
    }
    layer.hidden=false;
  }
  function select(number,waiting) {
    current=number;
    busy=waiting;
    const id=rows[number-1]?.forms?.family, group=data.layouts.get(id);
    family.value=id ? String(id) : '';
    family.disabled=alerts.disabled=busy;
    alerts.value=data.alerts.has(number) ? String(number) : '';
    const index=group?.pages.indexOf(current) ?? -1;
    previous.disabled=busy || index<=0;
    next.disabled=busy || !group || index===group.pages.length-1;
    previous.onclick=()=>show(group.pages[index-1]);
    next.onclick=()=>show(group.pages[index+1]);
    if (!group) info.textContent=number ? 'Page outside the layout index.' : 'Select a page.';
    else if (group.pages.length===1) info.textContent='Page '+number+' · unique layout';
    else {
      const count=letter=>group.regions.split(letter).length-1;
      info.textContent='Page '+number+' · '+count('F')+' fixed tiles · '+count('V')+' variable · '+
        (data.alerts.get(number)?.size ?? 0)+' unusual';
    }
    draw();
  }
  function load(pages=[]) {
    hide();
    rows=pages;
    data=layoutFamilies(rows);
    host.hidden=!data.layouts.size;
    family.replaceChildren(new Option('Choose a layout',''));
    alerts.replaceChildren(new Option('Choose a page',''));
    if (host.hidden) { host.open=false; return; }
    for (const [id,group] of data.layouts) {
      const size=group.pages.length;
      family.add(new Option('Layout '+id+' · '+size+(size===1 ? ' page' : ' pages'),id));
    }
    for (const n of [...data.alerts.keys()].sort((a,b)=>a-b)) {
      const size=data.alerts.get(n).size;
      alerts.add(new Option('Page '+n+' · '+(size ? size+' unusual tiles' : 'unique layout'),n));
    }
    review.hidden=!data.alerts.size;
    summary.textContent=data.recurring+' recurring layouts · '+data.alerts.size+' pages to review'+
      (data.unclassified ? ' · '+data.unclassified+' unclassified' : '');
    select(current,busy);
  }
  family.onchange=()=>{
    if (family.value) show(data.layouts.get(Number(family.value)).pages[0]);
    else select(current,busy);
  };
  alerts.onchange=()=>{
    if (alerts.value) show(Number(alerts.value));
    else select(current,busy);
  };
  host.ontoggle=mode.onchange=draw;
  return {load,select,hide};
}
