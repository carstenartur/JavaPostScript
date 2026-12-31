// Merge per-page, opt-in metadata. Do not retain source text or thumbnail data.
export function resourceSummary(pages) {
  const fonts=new Map();
  let images=0,bytes=0,largest=0,largestPage=0,truncated=false;
  for (const {number,resourceAudit:a} of pages) {
    if (!a || a.truncated) truncated=true;
    if (!a?.fonts) continue;
    images+=a.images;
    bytes+=a.argbBytes;
    if (a.largestArgbBytes>largest) {
      largest=a.largestArgbBytes;
      largestPage=number;
    }
    for (const face of a.fonts) {
      if (!fonts.has(face.name)) {
        if (fonts.size>=256) { truncated=true;continue; }
        fonts.set(face.name,{name:face.name,pages:[],runs:0,mapped:0,missing:0,substituted:false});
      }
      const f=fonts.get(face.name);
      f.pages.push(number);
      f.runs+=face.runs;
      f.mapped+=face.mapped;
      f.missing+=face.missing;
      f.substituted||=face.substituted;
    }
  }
  return {fonts:[...fonts.values()],images,bytes,largest,largestPage,truncated};
}

export function resourceTools(host,show,element) {
  const panel=element('details'), list=element('div');
  list.className='textMatches';
  host.append(panel);
  const title=element('summary','Fonts & resources'), status=element('p');
  panel.append(title,status,list);
  let rows,busy;
  function link(page,text) {
    const button=element('button',text);
    button.type='button';
    button.disabled=!!busy;
    button.onclick=()=>{if (!busy) show(page);};
    return button;
  }
  function load(pages) {
    if (pages===rows) return;
    rows=pages;
    list.replaceChildren();
    if (!pages.length) {
      panel.open=false;
      status.textContent='Choose Scan job to inspect fonts and images.';
      return;
    }
    const {fonts,images,bytes,largest,largestPage,truncated}=resourceSummary(pages);
    status.textContent=fonts.length+' fonts · '+images+' image draws · '+bytes.toLocaleString('en')+
      ' bytes if decoded to ARGB, counting repeats.'+(truncated ? ' Inventory incomplete.' : '');
    if (largest) list.append(link(largestPage,'Largest image · '+largest.toLocaleString('en')+' bytes · Page '+largestPage));
    for (const f of fonts) {
      const row=element('details');
      row.append(element('summary',f.name+(f.substituted ? ' · substitution' : '')+
        (f.missing ? ' · '+f.missing+' mapping gaps' : '')+' · '+f.pages.length+' pages'),
        element('p',f.runs+' runs · '+f.mapped+' mapped · '+f.missing+' without reliable text'));
      let i=0;
      const more=element('button','More pages');
      more.onclick=()=>{
        more.remove();
        for (const page of f.pages.slice(i,i+50)) row.append(link(page,'Page '+page));
        i+=50;
        if (i<f.pages.length) row.append(more);
      };
      row.ontoggle=()=>{if (row.open && !i) more.onclick();};
      list.append(row);
    }
  }
  return {load,busy(value) {
    busy=value;
    for (const button of list.querySelectorAll('button')) button.disabled=value;
  }};
}
