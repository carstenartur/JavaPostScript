import names from './engine/operators.js';
import { lex } from './language.js';
const operators = new Set(names);

export function editor(input, layer) {
  let tokens = [], active, pending, marked = [], problems = [];
  const byOffset = new Map();
  function sync() {
    layer.scrollTop = input.scrollTop;
    layer.scrollLeft = input.scrollLeft;
  }
  function refresh() {
    cancelAnimationFrame(pending);
    pending = 0;
    active = undefined;
    byOffset.clear();
    marked = [];
    problems = [];
    const text = input.value;
    const fragment = document.createDocumentFragment();
    tokens = Array.from(lex(text, operators));
    for (const token of tokens) {
      const span = document.createElement('span');
      span.textContent = text.slice(token.start, token.end);
      span.className = token.kind;
      token.span = span;
      byOffset.set(token.start, token);
      fragment.append(span);
    }
    fragment.append('\n');
    layer.replaceChildren(fragment);
    sync();
  }
  function schedule() {
    cancelAnimationFrame(pending);
    pending = requestAnimationFrame(refresh);
  }
  function focus(offset) {
    if (pending && offset >= 0) refresh();
    active?.classList.remove('current');
    active = byOffset.get(offset)?.span;
    if (!active) return;
    active.classList.add('current');
    const y = active.offsetTop, x = active.offsetLeft;
    if (y < input.scrollTop || y + 28 > input.scrollTop + input.clientHeight)
      input.scrollTop = y - input.clientHeight / 3;
    if (x < input.scrollLeft || x + active.offsetWidth > input.scrollLeft + input.clientWidth)
      input.scrollLeft = x - 30;
    sync();
  }
  input.addEventListener('scroll', sync);
  function mark(stops) {
    for (const token of tokens) token.span.classList.toggle('breakpoint', stops.has(token.start));
  }
  function trace(offset, path = [], callers = [], style = []) {
    if (pending && offset >= 0) refresh();
    for (const span of marked) span.classList.remove('painted','geometry','caller','appearance');
    marked = [];
    function add(at, kind) {
      const span = byOffset.get(at)?.span;
      if (span) {
        span.classList.add(kind);
        marked.push(span);
      }
    }
    for (const at of callers) add(at,'caller');
    for (const at of style) add(at,'appearance');
    for (const at of path) add(at,'geometry');
    add(offset,'painted');
  }
  function diagnose(items) {
    if (pending && items.length) refresh();
    for (const span of problems) span.classList.remove('issue-error','issue-warning','issue-info');
    problems = [];
    for (const item of items) {
      const span = byOffset.get(item.start)?.span;
      if (span) {
        span.classList.add('issue-' + item.severity);
        problems.push(span);
      }
    }
  }
  function reveal(offset, end, focusEditor = true) {
    const token = byOffset.get(offset);
    if (!token) return;
    if (focusEditor) input.focus({preventScroll:true});
    input.setSelectionRange(offset, end ?? token.end);
    const y = token.span.offsetTop;
    input.scrollTop = y - input.clientHeight / 3;
    input.scrollLeft = Math.max(0, token.span.offsetLeft - 35);
    sync();
  }
  return {refresh, schedule, focus, mark, trace, diagnose, reveal, cursor() {
    if (pending) refresh();
    return tokens.find(t => t.end > input.selectionStart && t.kind && t.kind !== 'comment')?.start;
  }};
}
