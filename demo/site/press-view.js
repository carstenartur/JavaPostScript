// Display estimates use the same neutral replacement as document-core Surface.
import {money} from './job-report.js';
const $=id=>document.getElementById(id);
const names=['Cyan','Magenta','Yellow','Black'];
const percent=value=>(100*value).toFixed(3)+'%';

export function proof({width,height,data},mode,limit) {
  const result=new Uint8ClampedArray(data.length);
  const channel=names.indexOf(mode);
  let peak=0,above=0;
  for (let i=0;i<data.length;i+=4) {
    const r=data[i],g=data[i+1],b=data[i+2],max=Math.max(r,g,b);
    const total=(2*max+255-r-g-b)/255;
    peak=Math.max(peak,total);
    if (total>limit) above++;
    const gray=.2126*r+.7152*g+.0722*b;
    let v=gray;
    if (channel>=0) v=channel===3 ? max : 255-max+data[i+channel];
    result[i]=result[i+1]=result[i+2]=v;
    if (mode==='Trace') {
      if (r!==g || g!==b) {
        result[i]=210;result[i+1]=0;result[i+2]=78;
      } else result[i]=result[i+1]=result[i+2]=195+60*gray/255;
    } else if (mode==='Heat') {
      result[i]=total>limit ? 210 : 255-127*total;
      result[i+1]=total>limit ? 0 : 255-62*total;
      result[i+2]=total>limit ? 78 : 255-72*total;
    }
    result[i+3]=255;
  }
  return {image:new ImageData(result,width,height),peak,over:above/(width*height)};
}

export function pressView(show,alternate,isolate,getState) {
  let pages=[],current,selected,disabled;
  const host=$('pressView');
  function candidates() {
    const threshold=$('colorLimit');
    const eligible=pages.filter(({coverage:c})=>threshold.checkValidity() &&
      c.colored>0 && c.colored<=threshold.valueAsNumber/100);
    const list=$('tracePages');
    list.replaceChildren(new Option(eligible.length+' candidate sides',''));
    for (const row of eligible)
      list.add(new Option('Page '+row.number+' · '+percent(row.coverage.colored),row.number));
    list.disabled=disabled || !eligible.length;
    const valid=$('rates').checkValidity();
    const diff=Math.round($('color').valueAsNumber*1e6)-Math.round($('mono').valueAsNumber*1e6);
    $('savings').textContent=valid ? 'Possible saving · '+money(BigInt(Math.max(0,diff))*
      BigInt(eligible.length)*BigInt($('sets').valueAsNumber)) : 'Enter both rates above to estimate savings.';
  }
  function inks() {
    const row=pages[current-1];
    if (!row) return;
    const full=$('inkRate').valueAsNumber;
    const measured=$('inkRate').checkValidity() && Number.isFinite(full);
    let sum=0;
    for (const item of pages) sum+=Object.values(item.coverage.plates).reduce((a,b)=>a+b,0)
      *item.width*item.height*(.0254/72)**2;
    $('weight').textContent=measured ? (sum*full).toFixed(4)+' g per job' : 'Set a measured rate for mass.';
    const curve=$('inkTrend');
    const ctx=curve.getContext('2d');
    ctx.clearRect(0,0,curve.width,curve.height);
    pages.forEach(({coverage,number},i)=>{
      const h=Object.values(coverage.plates).reduce((a,b)=>a+b,0)*curve.height/2;
      ctx.fillStyle=number===current?'#b90047':'#006957';
      ctx.fillRect(i*curve.width/pages.length,curve.height-h,Math.max(1,curve.width/pages.length-1),h);
    });
  }
  function select(number,busy) {
    current=number;disabled=busy;
    const row=pages[number-1];
    $('tracePages').disabled=busy || $('tracePages').options.length<2;
    $('proof').disabled=busy || !row;
    const sources=$('origins');
    if (selected!==row) {
      selected=row;
      sources.replaceChildren();
      $('peak').textContent='';
      $('colorBounds').textContent=row?.colorBox ? 'Visible color · x, y, width, height in px · '+row.colorBox.join(', ') : 'No visible color';
      if (row?.colorBox) for (const [operation,offset] of row.sources) {
        const button=document.createElement('button');
        const label='Paint '+(operation+1)+(offset<0 ? '' : ' · byte '+offset);
        button.textContent=label;
        button.onclick=()=>isolate(operation);
        sources.append(button);
        if (offset>=0) getState().file.slice(offset,offset+48).text().then(text=>{
          button.textContent=label+' · '+text.split(/[\s(){}<>/%]/)[0].slice(0,32);
        }).catch(()=>{});
      }
      inks();
    }
    for (const button of sources.children) button.disabled=busy;
  }
  $('tracePages').onchange=e=>{ if (e.target.value) show(Number(e.target.value)); };
  $('colorLimit').oninput=candidates;
  $('rates').addEventListener('input',candidates);
  $('inkRate').oninput=inks;
  $('inkTrend').onclick=e=>{
    if (!disabled && pages.length) show(Math.min(pages.length,1+Math.floor(e.offsetX*pages.length/e.currentTarget.clientWidth)));
  };
  $('proof').onclick=()=>{
    if (!$('inkLimit').reportValidity()) return;
    const mode=$('proofMode').value;
    const {image,peak,over}=proof(getState().original,mode,$('inkLimit').valueAsNumber/100);
    alternate(image,mode+' · page '+current);
    $('peak').textContent='Peak '+percent(peak)+' · '+percent(over)+' over the limit';
  };
  return {select,load(rows) {
    pages=rows||[];host.hidden=!pages.length;
    candidates();select(current,disabled);
  }};
}
