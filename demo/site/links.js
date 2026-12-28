import {lessons} from './lessons.js';

const limit = 8192;
function validate(raw) {
  if (!raw.trim() || raw.includes('\0') || raw.length > limit)
    throw Error('Use nonempty text without NUL, up to 8192 characters.');
  return raw;
}

export function linkFor(base,raw) {
  const url = new URL(base);
  url.search = '';
  const lesson = [...lessons].find(([,text])=>text===raw);
  url.hash = lesson ? 'lesson='+lesson[0] : 'debug='+encodeURIComponent(validate(raw));
  if (url.href.length > limit) throw Error('Link exceeds 8192 characters. Share the file instead.');
  return url.href;
}

export function linkedProgram(hash) {
  if (!/^#(lesson|debug)=/.test(hash)) return;
  if (hash.length > limit) throw Error('Debugger link too long.');
  if (hash.startsWith('#lesson=')) {
    const id = hash.slice(8);
    if (!lessons.has(id)) throw Error('Unknown lesson.');
    return {name:'Lesson '+id,raw:lessons.get(id),linked:true};
  }
  return {name:'Shared source',raw:validate(decodeURIComponent(hash.slice(7))),linked:true};
}

export function connectLinks({snapshot,source,example,edited}) {
  const get = id=>document.getElementById(id);
  const share = get('share'), field = get('linkText'), label = get('linkStatus');
  share.hidden = false;
  function clearLink() {
    field.hidden = true;
    field.value = label.textContent = '';
  }
  share.onclick = async () => {
    clearLink();
    try {
      const url = linkFor(location.href,source());
      field.value = url;
      field.hidden = false;
      label.textContent = 'Anyone with the link can read this source.';
      try {
        await navigator.clipboard.writeText(url);
        if (field.value === url) label.textContent += ' Link copied.';
      } catch {
        if (field.value === url) field.select();
      }
    } catch (error) { label.textContent = error.message; }
  };
  function open(first) {
    if (!first && !/^#(lesson|debug)=/.test(location.hash)) return;
    if (!first && edited() && !confirm('Replace your edits with the linked program?')) return;
    clearLink();
    try {
      const incoming = linkedProgram(location.hash);
      if (incoming) snapshot(incoming);
      else if (first) example();
    } catch (error) {
      snapshot({name:'Invalid link',raw:'',linked:true});
      label.textContent = 'Cannot open debugger link. ' + error.message;
    }
  }
  window.addEventListener('hashchange',()=>open(false));
  open(true);
}
