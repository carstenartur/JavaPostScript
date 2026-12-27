import names from './engine/operators.js';
const operators = new Set(names);
const number = /^[+-]?(?:\d+#[0-9a-z]+|(?:\d+\.?\d*|\.\d+)(?:e[+-]?\d+)?)$/i;
const delimiter = /[\s%()<>\[\]{}/]/;

// Preserve every source offset, including whitespace and incomplete editor input.
function* lex(source) {
  let i = 0;
  while (i < source.length) {
    const start = i, ch = source[i++];
    let kind = '';
    if (ch === '%') {
      kind = 'comment';
      while (i < source.length && source[i] !== '\n') i++;
    } else if (ch === '(') {
      kind = 'string';
      let depth = 1;
      while (i < source.length && depth) {
        const c = source[i++];
        if (c === '\\' && i < source.length) i++;
        else if (c === '(') depth++;
        else if (c === ')') depth--;
      }
    } else if (ch === '<' && source[i] !== '<') {
      kind = 'string';
      const end = source[i] === '~' ? '~>' : '>';
      const close = source.indexOf(end, i);
      i = close < 0 ? source.length : close + end.length;
    } else if (/\s/.test(ch)) {
      while (i < source.length && /\s/.test(source[i])) i++;
    } else if (ch === '/' || !delimiter.test(ch)) {
      if (ch === '/' && source[i] === '/') i++;
      while (i < source.length && !delimiter.test(source[i])) i++;
      const word = source.slice(start, i);
      kind = ch === '/' ? 'name' : number.test(word) ? 'number' :
        operators.has(word) ? 'operator' : 'custom';
    } else {
      kind = 'bracket';
      if ((ch === '<' || ch === '>') && source[i] === ch) i++;
    }
    yield {start, end: i, kind};
  }
}

export function editor(input, layer) {
  let tokens = [], active, pending;
  function sync() {
    layer.scrollTop = input.scrollTop;
    layer.scrollLeft = input.scrollLeft;
  }
  function refresh() {
    active = undefined;
    const text = input.value;
    const fragment = document.createDocumentFragment();
    tokens = Array.from(lex(text));
    for (const token of tokens) {
      const span = document.createElement('span');
      span.textContent = text.slice(token.start, token.end);
      span.className = token.kind;
      token.span = span;
      fragment.append(span);
    }
    fragment.append('\n');
    layer.replaceChildren(fragment);
    sync();
  }
  function focus(offset) {
    active?.classList.remove('current');
    active = tokens.find(t => t.start === offset)?.span;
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
  input.addEventListener('input', () => {
    cancelAnimationFrame(pending);
    pending = requestAnimationFrame(refresh);
  });
  function mark(stops) {
    for (const token of tokens) token.span.classList.toggle('breakpoint', stops.has(token.start));
  }
  return {refresh, focus, mark, cursor() {
    return tokens.find(t => t.end > input.selectionStart && t.kind && t.kind !== 'comment')?.start;
  }};
}
