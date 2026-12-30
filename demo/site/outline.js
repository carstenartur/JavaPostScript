// Display hints only. Never split the program, alter execution, or assume that a
// DSC page maps to one output side (copies, loops, showpage inside procedures).
function label(text) {
  const value = text.trim();
  const raw = value.startsWith('(') && value.endsWith(')') ?
    value.slice(1,-1).replace(/\\([0-7]{1,3}|.)/g, (_, c) =>
      /^[0-7]/.test(c) ? String.fromCharCode(parseInt(c,8) & 255) : c) : value;
  return raw.slice(0,160).replace(/[\x00-\x1f\x7f-\x9f]/g,' ');
}

export function outline(source) {
  const pages = [], nested = [], sections = [];
  let truncated = false, page;
  // Offsets are byte offsets because the worker preserves every input octet.
  function record(type,name,offset) {
    if (sections.length === 256) {
      truncated = true;
      if (type !== 'Trailer') return;
      sections.pop();
    }
    sections.push({type,name:label(name),offset,page});
  }
  let i = 0, depth = 0, stringEnd = '', title = '', declared, trailer = false;
  const invalid = {pages:[], warning:'Inconsistent or unsupported DSC. Using output numbers only.'};
  function nextLine() {
    while (i < source.length && source[i] !== '\r' && source[i] !== '\n') i++;
    if (i < source.length && source[i++] === '\r' && source[i] === '\n') i++;
  }

  while (i < source.length) {
    // Only column-one DSC comments outside multiline strings can introduce records.
    if (!depth && !stringEnd && source.startsWith('%%', i)) {
      const start = i;
      nextLine();
      if (i-start > 4096) return invalid;
      const line = source.slice(start+2,i).trimEnd();
      if (/^Begin(Binary|Data):/.test(line)) {
        const data = /^Begin(Binary|Data):\s*(\d+)(?:\s+(?:ASCII|Binary|Hex))?(?:\s+(Bytes|Lines))?$/.exec(line);
        if (!data || +data[2] > source.length - i) return invalid;
        if (data[3] === 'Lines') {
          for (let count = +data[2]; count; count--) {
            if (i >= source.length) return invalid;
            nextLine();
          }
        } else {
          i += +data[2];
          if (source[i] === '\r') i++;
          if (source[i] === '\n') i++;
        }
        const end = i;
        nextLine();
        if (source.slice(end,i).trimEnd() !== '%%End' + data[1]) return invalid;
        continue;
      }
      const block = /^(Begin|End)(Document|File|Resource|Font|ProcSet|Feature|Preview)(?:$|:|\s)/.exec(line);
      if (block) {
        if (block[1] === 'Begin') {
          if (nested.length === 64) return invalid;
          if (['Document','File','Resource','Font','ProcSet'].includes(block[2]))
            record(block[2],line.slice(block[0].length),start);
          nested.push(block[2]);
        } else if (nested.pop() !== block[2]) return invalid;
        continue;
      }
      if (nested.length) continue;
      if (line === 'PageTrailer') page = undefined;
      if (line === 'Trailer') {
        page = undefined;
        trailer = true;
        record('Trailer','',start);
      }
      if (line === 'BeginProlog' || line === 'BeginSetup') {
        page = undefined;
        record(line.slice(5),'',start);
      }
      if (line === 'EOF') break;
      if (line.startsWith('Title:') && !title) title = label(line.slice(6));
      if (line.startsWith('Pages:') && !line.includes('(atend)')) {
        const value = /^Pages:\s*(\d+)(?:\s+-?[01])?$/.exec(line);
        if (!value || +value[1] > 10000 || (declared != null && declared !== +value[1])) return invalid;
        declared = +value[1];
      }
      if (line.startsWith('Page:')) {
        const split = Math.max(line.lastIndexOf(' '), line.lastIndexOf('\t'));
        const ordinal = line.slice(split+1);
        if (trailer || pages.length >= 10000 || !/^\d+$/.test(ordinal) || +ordinal !== pages.length+1) return invalid;
        pages.push({label:label(line.slice(5,split))});
        page = pages.length;
      }
      if (line.startsWith('PageMedia:') && pages.length) pages.at(-1).media = label(line.slice(10));
      continue;
    }
    // The body of an imported document or resource may contain its own
    // currentfile filters. Its lexical state must never escape into the parent.
    if (nested.length) { nextLine(); continue; }
    while (i < source.length && source[i] !== '\r' && source[i] !== '\n') {
      const c = source[i++];
      if (depth) {
        if (c === '\\' && i < source.length && source[i] !== '\n' && source[i] !== '\r') i++;
        else if (c === '(') depth++;
        else if (c === ')') depth--;
      } else if (stringEnd) {
        if (c === '>' && (stringEnd === '>' || source[i-2] === '~')) stringEnd = '';
      } else if (c === '%') break;
      else if (c === '(') depth = 1;
      else if (c === '<') {
        if (source[i] === '<') i++;
        else stringEnd = source[i] === '~' ? '~>' : '>';
      }
    }
    nextLine();
  }
  if (depth || stringEnd || nested.length || (declared != null && pages.length && declared !== pages.length))
    return invalid;
  return {title,declared,pages,sections,truncated};
}
