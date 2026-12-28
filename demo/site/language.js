// Lossless editor lexer. Offsets are indices into the original source, including CRLF.
// No interpreter import: analysis never evaluates a program or resolves a name.
const space = /[\x00\t\n\f\r ]/;
const delimiter = /[\x00\t\n\f\r %()<>\[\]{}/]/;
const number = /^[+-]?(?:\d+#[0-9a-z]+|(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?)$/i;
const closing = new Map([['{', '}'], ['[', ']'], ['<<', '>>']]);
const isClose = word => word === '}' || word === ']' || word === '>>';

function valid85(source, start, end) {
  let n = 0, group = 0;
  for (let i = start; i < end; i++) {
    const c = source[i];
    if (space.test(c) || (c === 'z' && !n)) continue;
    if (c < '!' || c > 'u') return false;
    group = group * 85 + c.charCodeAt(0) - 33;
    if (++n === 5) {
      if (group > 0xffffffff) return false;
      n = group = 0;
    }
  }
  if (n === 1) return false;
  if (n) for (let j = n; j < 5; j++) group = group * 85 + 84;
  return group <= 0xffffffff;
}

export function* lex(source, operators) {
  let i = 0;
  while (i < source.length) {
    const start = i, ch = source[i++];
    let kind = '', problem;
    if (ch === '%') {
      kind = 'comment';
      while (i < source.length && !/[\n\r]/.test(source[i])) i++;
    } else if (ch === '(') {
      kind = 'string';
      let depth = 1;
      while (i < source.length && depth) {
        const c = source[i++];
        if (c === '\\' && i < source.length) i++;
        else if (c === '(') depth++;
        else if (c === ')') depth--;
      }
      if (depth) problem = 'Unclosed string. Expected ).';
    } else if (ch === '<' && source[i] !== '<') {
      kind = 'string';
      const ascii85 = source[i] === '~', end = ascii85 ? '~>' : '>';
      const close = source.indexOf(end, i + Number(ascii85));
      if (close < 0) problem = 'Unclosed string. Expected ' + end + '.';
      else if (ascii85 && !valid85(source, i + 1, close)) problem = 'Invalid ASCII85 string.';
      else if (!ascii85 && /[^\da-fA-F\x00\t\n\f\r ]/.test(source.slice(i, close)))
        problem = 'Invalid hexadecimal string.';
      i = close < 0 ? source.length : close + end.length;
    } else if (space.test(ch)) {
      while (i < source.length && space.test(source[i])) i++;
    } else if (ch === '/' || !delimiter.test(ch)) {
      if (ch === '/' && source[i] === '/') i++;
      while (i < source.length && !delimiter.test(source[i])) i++;
      const word = source.slice(start, i);
      kind = ch === '/' ? 'name' : number.test(word) ? 'number' :
        operators?.has(word) ? 'operator' : 'custom';
    } else {
      kind = 'bracket';
      if ((ch === '<' || ch === '>') && source[i] === ch) i++;
      else if (ch === ')' || ch === '>') problem = 'Unexpected ' + ch + '.';
    }
    const token = {start, end: i, kind};
    if (problem) token.problem = problem;
    yield token;
  }
}

// Raw reads share the scanner cursor. Never assume that their payload is program text.
function opaque(kind, word) {
  if (kind === 'string') return false;
  if (kind === 'comment') return /^%%Begin(Data|Binary|Preview|Document)\b/.test(word);
  return /[\x00-\x08\x0b\x0e-\x1f\x7f-\x9f]/.test(word) ||
    /^\/{0,2}(currentfile|eexec|setobjectformat|cvx|cvn|StartData)$/.test(word);
}

// Only reason about a known straight-line prefix. Any unmodelled stack effect
// (including a user procedure) terminates inference, even if its name looks familiar.
const effects = new Map();
for (const [words, need, give] of [
  ['dup', 1, 2], ['pop setlinewidth setgray rotate show', 1, 0],
  ['add sub mul div idiv mod', 2, 1], ['exch', 2, 2],
  ['moveto lineto rmoveto rlineto translate scale', 2, 0], ['setrgbcolor', 3, 0],
  ['arc arcn', 5, 0], ['curveto rcurveto', 6, 0],
  ['newpath closepath stroke fill eofill gsave grestore', 0, 0]
]) for (const word of words.split(' ')) effects.set(word, [need, give]);

export function analyze(source, operators) {
  const diagnostics = [], braces = [], marks = [], names = new Set(), unknown = new Map();
  function report({start, end}, severity, message) {
    if (diagnostics.length < 100) diagnostics.push({start, end, severity, message});
  }
  let height = 0;
  for (const t of lex(source, operators)) {
    const word = source.slice(t.start, t.end);
    if (opaque(t.kind, word)) {
      report(t, 'info', 'Analysis stopped before potentially byte-sensitive data.');
      return diagnostics;
    }
    if (!t.kind || t.kind === 'comment') continue;
    if (t.problem) report(t, 'error', t.problem);
    if (word === '{') braces.push(t);
    else if (word === '}') {
      if (!braces.pop()) report(t, 'error', 'Unexpected } without a procedure.');
    } else if (closing.has(word)) marks.push({token: t, close: closing.get(word)});
    else if (isClose(word) && marks.pop()?.close !== word)
      report(t, 'warning', 'Check the stack mark for ' + word + '. It may be created dynamically.');

    if (t.kind === 'name') names.add(word.slice(1));
    if (t.kind === 'custom' && word.length >= 4 && word.length <= 32 && unknown.size < 100)
      unknown.set(word, t);
    if (height === null) continue;
    if (word.startsWith('//')) height = null;
    else if (['number', 'name', 'string'].includes(t.kind)) height++;
    else if (effects.has(word)) {
      const [need, give] = effects.get(word);
      if (height < need) {
        report(t, 'warning', 'Possible stack underflow. ' + word + ' needs ' + need + (need === 1 ? ' operand.' : ' operands.'));
        height = null;
      } else height += give - need;
    } else height = null;
  }
  for (const t of braces) report(t, 'error', 'Unclosed procedure. Expected }.');
  for (const {token, close} of marks)
    report(token, 'warning', 'Check for a matching ' + close + ' or dynamic stack operation.');
  // Never label an unknown executable name as undefined. Suggest near spellings only.
  if (operators) for (const [word, token] of unknown) {
    if (names.has(word)) continue;
    for (const op of operators) {
      if (!near(word, op)) continue;
      report(token, 'warning', 'Possible spelling mistake. Did you mean ' + op + '?');
      break;
    }
  }
  return diagnostics.sort((a, b) => a.start - b.start);
}

function near(a, b) {
  if (Math.abs(a.length - b.length) > 1) return false;
  let i = 0;
  while (i < a.length && a[i] === b[i]) i++;
  if (a.length > b.length) return a.slice(i + 1) === b.slice(i);
  if (b.length > a.length) return a.slice(i) === b.slice(i + 1);
  return a.slice(i + 1) === b.slice(i + 1) ||
    (a[i] === b[i + 1] && a[i + 1] === b[i] && a.slice(i + 2) === b.slice(i + 2));
}

// Formatting only edits whitespace between tokens. Preserve comment positions
// for DSC consumers and leave every byte inside literals (including newlines) intact.
function layout(source, indent, caret) {
  if (!Number.isInteger(indent) || indent < 1 || indent > 8) throw new RangeError('Invalid indent.');
  const stack = [], tokens = [];
  let previous = 0, line = 0, columns = 0;
  for (const token of lex(source)) {
    const {start, end, kind} = token;
    const word = source.slice(start, end);
    if (opaque(kind, word)) throw new Error('Formatting disabled for possibly byte-sensitive input.');
    if (caret !== undefined && start >= caret) continue;
    if (token.problem) throw new Error(token.problem);
    if (!kind) continue;
    if (caret !== undefined && end > caret) {
      if (kind === 'string') throw new Error('Inside a string.');
      continue;
    }
    const gap = source.slice(previous, start);
    const newline = Math.max(gap.lastIndexOf('\n'), gap.lastIndexOf('\r'));
    if (newline >= 0) line++;
    const open = isClose(word) ? stack.pop() : null;
    if (isClose(word) && open?.expected !== word)
      throw new Error('Cannot determine indentation at ' + word + '.');
    if (caret === undefined) {
      token.lineStart = newline >= 0 ? previous + newline + 1 : previous === 0 ? 0 : -1;
      token.depth = stack.length;
      token.word = word;
      // Ignore the old horizontal padding when deciding whether to wrap. This
      // makes the decision stable if the user formats the result again.
      if (word === '}' && open.line === line && columns - open.column + 1 > 80)
        open.split = token.split = true;
      tokens.push(token);
    }
    if (closing.has(word)) {
      if (stack.length >= 128) throw new Error('Nesting too deep to indent.');
      token.line = line;
      token.column = columns;
      token.expected = closing.get(word);
      stack.push(token);
    }
    if (/[\r\n]/.test(word)) line++;
    columns += word.length + 1;
    previous = end;
  }
  if (caret !== undefined) return ' '.repeat(stack.length * indent);
  if (stack.length) throw new Error('Incomplete block. Expected ' + stack.at(-1).expected + '.');
  return tokens;
}

export function indentation(source, caret, indent = 2) {
  if (!Number.isInteger(caret) || caret < 0 || caret > source.length) return null;
  try { return layout(source, indent, caret); }
  catch { return null; }
}

export function format(source, {start = 0, end = source.length, indent = 2} = {}) {
  if (!Number.isInteger(start) || !Number.isInteger(end) || start < 0 || end < start || end > source.length)
    throw new RangeError('Invalid selection.');
  const tokens = layout(source, indent);
  const eol = source.match(/\r\n?|\n/)?.[0] ?? '\n';
  const parts = [];
  let previous, from = 0, length = source.length;
  for (const t of tokens) {
    const first = t.lineStart >= 0;
    const left = first ? t.lineStart : previous.end;
    if (start <= left && t.start < end && !/^%[!%]/.test(t.word) && /^[\t ]*$/.test(source.slice(left, t.start))) {
      let whitespace;
      if (first) whitespace = ' '.repeat(t.depth * indent);
      else if (previous.word === '{' || t.word === '}') {
        if ((previous.split && previous.word === '{') || (t.split && t.word === '}'))
          whitespace = eol + ' '.repeat(t.depth * indent);
        else if (!(previous.word === '{' && t.word === '}')) whitespace = ' ';
      }
      if (whitespace !== undefined && whitespace !== source.slice(left, t.start)) {
        length += whitespace.length - (t.start - left);
        if (length > 262144) throw new Error('Formatted program exceeds the editor limit.');
        parts.push(source.slice(from, left), whitespace);
        from = t.start;
      }
    }
    previous = t;
  }
  parts.push(source.slice(from));
  return parts.join('');
}
