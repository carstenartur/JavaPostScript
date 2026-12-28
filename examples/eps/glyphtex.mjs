// Run inside the compile worker, just before mounting the in-memory file list.
import {convertEpsToPdf} from '../../browser/index.js';

function replaceFigures(text, edits) {
  // Support literal single-line graphicx references only. Skip unescaped TeX comments.
  return text.replace(/^(?:\\.|[^%\\\r\n])+/gm, line => line.replace(
    /(\\includegraphics\*?\s*(?:\[[^\]\r\n]*\]\s*)?\{)([^{}]+\.eps)\}/gi,
    (match, command, path) => edits.has(path) ? command + edits.get(path) + '}' : match));
}

export async function withEpsFigures(files,{engine='wasm',signal,fonts}={}) {
  const names = new Set(files.map(f=>f.name));
  const edits = new Map(), generated = [];
  if (names.size !== files.length) throw Error('Duplicate compile file');
  for (const {name,data,text} of files) {
    signal?.throwIfAborted();
    if (!/\.eps$/i.test(name)) continue;
    if (!/^[\w. -]+(\/[\w. -]+)*$/.test(name) || name.split('/').some(s=>s==='.' || s==='..'))
      throw Error('Expected a relative figure path');
    const pdf = name.slice(0,-4)+'.pdf';
    if (names.has(pdf)) throw Error('PDF name conflict: '+pdf);
    names.add(pdf);
    const bytes = await convertEpsToPdf(data ?? text,{engine,fonts});
    signal?.throwIfAborted();
    generated.push({name:pdf,data:bytes});
    edits.set(name,pdf);
  }
  const compileFiles = files.map(file => /\.tex$/i.test(file.name) && typeof file.text==='string'
    ? {...file,text:replaceFigures(file.text,edits)} : file);
  return compileFiles.concat(generated);
}
