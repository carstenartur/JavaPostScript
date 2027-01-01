import {createWorker} from './platform.js';
import {indentation} from './language.js';

// Each request belongs to one source revision. Opening, editing or replacing
// the document disposes the worker, including a pending format operation.
export function editorTools(code, view, source, replace) {
  const get = id => document.getElementById(id);
  const live = get('live'), list = get('problems'), message = get('analysisStatus');
  const spaces = () => Number(get('indentWidth').value);
  let worker, timer, checks = [], failure, backup;
  function show() {
    const doc = source();
    const items = (failure ? [failure, ...checks] : checks).map(item => ({
      ...item, start:doc.toEditor(item.start), end:doc.toEditor(item.end)
    }));
    view.diagnose(items);
    list.replaceChildren(...items.map(item => {
      const button = document.createElement('button');
      const place = item.start < 0 ? 'Generated' : 'L' + doc.line(item.start) + ' · ' + doc.column(item.start);
      button.textContent = place + ' · ' + item.severity + ' · ' + item.message;
      button.className = item.severity;
      button.disabled = item.start < 0;
      button.onclick = () => view.reveal(item.start, item.end > item.start ? item.end : undefined);
      const li = document.createElement('li');
      li.append(button);
      return li;
    }));
    list.hidden = !items.length;
  }
  function cancel() {
    clearTimeout(timer);
    worker?.terminate();
    worker = undefined;
  }
  function request(options) {
    cancel();
    message.textContent = options ? 'Formatting…' : 'Checking…';
    const current = worker = createWorker('./analysis-worker.js');
    function finish(data) {
      if (current !== worker) return;
      cancel();
      if (data.error) message.textContent = data.error;
      else if (options) {
        const previous = source().raw;
        if (previous === data.formatted) {
          message.textContent = 'Already formatted';
          return;
        }
        replace(data.formatted);
        backup = previous;
        get('undoFormat').hidden = false;
        message.textContent = 'Formatted';
      } else {
        checks = data.items;
        show();
        message.textContent = checks.length ? checks.length + (checks.length === 100 ? '+' : '') +
          ' static diagnostics' : 'No static issues found';
      }
    }
    current.onmessage = ({data}) => finish(data);
    current.onerror = () => finish({error:'Source tools unavailable.'});
    timer = setTimeout(() => finish({error:'Source analysis timed out.'}), 5000);
    current.postMessage({source:source().raw, options, level:Number(get("languageLevel").value)});
  }
  function changed() {
    cancel();
    checks = [];
    failure = backup = undefined;
    get('undoFormat').hidden = true;
    message.textContent = '';
    show();
    if (live.checked) timer = setTimeout(() => request(), 350);
  }
  function format() {
    const {selectionStart:start,selectionEnd:end} = code;
    const doc = source();
    request(start === end ? {indent:spaces()} :
      {start:doc.toSource(start),end:doc.toSource(end),indent:spaces()});
  }
  get('format').onclick = format;
  get('undoFormat').onclick = () => { if (backup !== undefined) replace(backup); };
  get('check').onclick = () => request();
  live.onchange = () => {
    cancel();
    if (live.checked) request();
    else {
      checks = [];
      message.textContent = '';
      show();
    }
  };
  code.addEventListener('keydown', event => {
    if (event.isComposing) return;
    if (event.shiftKey && event.altKey && event.code === 'KeyF') {
      event.preventDefault();
      format();
    } else if (event.key === 'Enter' && get('autoIndent').checked) {
      const indent = indentation(code.value, code.selectionStart, spaces());
      if (indent === null) return;
      event.preventDefault();
      if (code.value.length - (code.selectionEnd - code.selectionStart) + indent.length + 1 > code.maxLength) {
        message.textContent = 'Source exceeds the editor limit.';
        return;
      }
      code.setRangeText('\n' + indent, code.selectionStart, code.selectionEnd, 'end');
      code.dispatchEvent(new Event('input',{bubbles:true}));
    }
  });
  return {changed, runtime(error, offset = -1) {
    if (!failure && !error) return;
    failure = error ? {start:offset,end:offset,severity:'error',message:error} : undefined;
    show();
  }};
}
