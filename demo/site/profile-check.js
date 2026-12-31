// The viewer has a fixed 72 dpi page. Export the same units for PrintTool review.
const rules=[
  ['minFontPt','Minimum type · pt','fontPt',5],
  ['minImagePpi','Minimum image · ppi','imagePpi',150],
  ['minStrokePt','Minimum stroke · pt','strokePt',.25],
  ['maxMarkedPercent','Maximum marked · %','marked',100],
  ['traceColorPercent','Trace color · %','colored',.5]
];
export function checks(host,show) {
  const title=document.createElement('summary');
  title.textContent='Preflight profile';
  const form=document.createElement('form');
  form.onsubmit=e=>e.preventDefault();
  function field(label,control,name) {
    control.name=name;
    const tag=document.createElement('label');
    tag.append(label,control);
    form.append(tag);
    return control;
  }
  for (const [name,label,,value] of rules) {
    const input=field(label,document.createElement('input'),name);
    input.type='number'; input.step='any'; input.required=true; input.min=0;
    input.max=name.endsWith('Percent')?100:name==='minImagePpi'?100000:10000;
    input.value=String(value);
  }
  const blank=field('Blank sides',document.createElement('select'),'blank');
  for (const value of ['allow','reject','even-only']) blank.add(new Option(value,value));
  const reject=field('Reject substitution',document.createElement('input'),'rejectSubstitution');
  reject.type='checkbox';
  const output=document.createElement('output'),list=document.createElement('select');
  list.setAttribute('aria-label','Profile findings');
  const save=document.createElement('button');
  save.textContent='Save .properties';
  const note=document.createElement('p');
  note.textContent='Checks reported measurements only. Outline text may lack a size. Even-only assumes continuous duplex. Trace color is advisory.';
  host.append(title,form,output,list,save,note);
  let rows=[],busy=false;
  function refresh() {
    list.replaceChildren(new Option('Choose a page',''));
    list.disabled=true;
    save.disabled=!form.checkValidity();
    if (save.disabled) { output.textContent='Correct the marked values.'; return; }
    let errors=0,hints=0;
    for (const row of rows) {
      const flags=[];
      for (const [name,,key] of rules) {
        const limit=form.elements.namedItem(name).valueAsNumber;
        const actual=row.metrics[key];
        if (key==='marked' && 100*row.coverage.marked>limit || actual!=null && actual<limit) flags.push(name);
      }
      if (row.coverage.appearance==='BLANK' && (blank.value==='reject' ||
          blank.value==='even-only' && row.number%2)) flags.push('blank');
      if (reject.checked && row.metrics.substitution) flags.push('substitution');
      if (flags.length) errors++;
      const color=100*row.coverage.colored;
      if (color>0 && color<=form.elements.namedItem('traceColorPercent').valueAsNumber) {
        flags.push('trace color'); hints++;
      }
      if (flags.length) list.add(new Option('Page '+row.number+' · '+flags.join(', '),row.number));
    }
    output.textContent=errors+' sides failed · '+hints+' color hints';
    list.disabled=busy || list.options.length<2;
  }
  form.oninput=refresh;
  list.onchange=()=>{ if (list.value) show(Number(list.value)); };
  save.onclick=()=>{
    if (!form.reportValidity()) return;
    const lines=rules.map(([name])=>name+'='+form.elements.namedItem(name).valueAsNumber);
    lines.push('blank='+blank.value,'rejectSubstitution='+reject.checked);
    const link=document.createElement('a');
    link.download='press.properties';
    link.href=URL.createObjectURL(new Blob([lines.join('\n')+'\n'],{type:'text/plain'}));
    link.click();
    setTimeout(()=>URL.revokeObjectURL(link.href),30000);
  };
  return {
    load(pages=[]) { rows=pages; host.hidden=!rows.length; refresh(); },
    busy(value) { busy=value; list.disabled=busy || list.options.length<2; }
  };
}
