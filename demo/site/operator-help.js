// SPDX-License-Identifier: MIT
import {operatorInfo} from './operator-info.js';

function element(tag,text) {
  const item=document.createElement(tag);
  item.textContent=text;
  return item;
}

function external({label,href}) {
  const a=element('a',label);
  a.href=href;
  a.target='_blank';
  a.rel='noopener noreferrer';
  return a;
}

// The same editor is used by the browser and the VS Code webview. A fixed
// inspector lets touch and keyboard users follow links without chasing a popup.
export function operatorHelp({code,layer,host,level,reveal}) {
  const panel=document.createElement('details');
  const summary=element('summary','Operator help');
  const java=document.createElement('input');
  java.type='checkbox';
  java.id='javaDetails';
  const label=element('label',' Java implementation');
  label.prepend(java);
  const card=document.createElement('div');
  card.id='operatorCard';
  card.setAttribute('role','status');
  panel.append(summary,label,card);
  host.replaceChildren(panel);
  summary.title='Toggle operator help. Press Shift+F1 at the caret to open.';
  let paused, previous, offset, pending, shortcut;
  function show(at) {
    if (!panel.open) return;
    offset=at;
    const info=operatorInfo(code.value,at,level(),paused);
    card.replaceChildren();
    card.scrollTop=0;
    if (!info) {
      card.textContent='Hover over a name, tap it or move the caret. Shift+F1 shows help at the caret.';
      return;
    }
    const heading=element('b',info.name);
    card.append(heading,' · ',element('span',info.origin));
    if (info.effect) {
      const signature=element('code',info.effect);
      signature.title='Example stack effect, top at the right. Other operand forms may apply.';
      card.append(signature);
    }
    card.append(element('p',info.text));
    if (info.definition!==undefined) {
      const go=element('button','Go to definition');
      go.type='button';
      go.onclick=()=>reveal(info.definition);
      card.append(go);
    }
    if (java.checked && info.java) card.append(element('p','Java · '+info.java));
    for (const reference of info.references) {
      const links=document.createElement('div');
      if (reference.owner) links.append(element('span',reference.owner));
      for (const item of reference.links) links.append(external(item));
      if (java.checked) links.append(external(reference.java));
      card.append(links);
    }
  }
  function atCaret() {
    cancelAnimationFrame(pending);
    previous=undefined;
    show(code.selectionStart);
  }
  function refresh() {
    paused=undefined;
    offset=undefined;
    shortcut=false;
    previous=undefined;
    cancelAnimationFrame(pending);
    if (panel.open) card.textContent='Select a name to inspect its definition.';
  }
  function pause(value) {
    cancelAnimationFrame(pending);
    paused=value;
    previous=undefined;
    if (value) show(value.offset);
    else atCaret();
  }
  panel.ontoggle=()=>{
    if (panel.open && !shortcut) show(paused?.offset??code.selectionStart);
    shortcut=false;
    previous=undefined;
  };
  java.onchange=()=>show(offset);
  code.addEventListener('input',refresh);
  code.addEventListener('click',atCaret);
  code.addEventListener('keyup',event=>{
    if (/^(Arrow\w+|PageUp|PageDown|Home|End)$/.test(event.key)) atCaret();
  });
  code.addEventListener('keydown',event=>{
    if (event.key==='F1' && event.shiftKey) {
      event.preventDefault();
      shortcut=!panel.open;
      panel.open=true;
      atCaret();
    }
  });
  code.addEventListener('pointermove',event=>{
    if (!panel.open || event.pointerType==='touch' || event.buttons) return;
    cancelAnimationFrame(pending);
    pending=requestAnimationFrame(()=>{
      if (!panel.open) return;
      // Use the real syntax overlay geometry, including scroll offsets, tabs,
      // zoom and proportional Unicode fallback. Never intercept editor input.
      layer.classList.add('operatorProbe');
      let span;
      try {
        span=document.elementsFromPoint(event.clientX,event.clientY)
          .find(node=>node.parentElement===layer);
      } finally { layer.classList.remove('operatorProbe'); }
      if (!span || span===previous || !span.className) return;
      previous=span;
      const prefix=document.createRange();
      prefix.selectNodeContents(layer);
      prefix.setEndBefore(span);
      show(prefix.toString().length);
    });
  });
  return {pause,refresh};
}
