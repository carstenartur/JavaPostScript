// Only the bounded PostScript interpreter sees source entered by a visitor.
let renderer;
async function load(engine) {
  if (engine === 'js') return import('./engine/debug/postscript.js');
  await import('./engine/debug/classes.wasm-runtime.js');
  const wasm = await globalThis.TeaVM.wasmGC.load(new URL('./engine/debug/postscript.wasm', import.meta.url).href);
  return wasm.exports;
}

function unpack(result) {
  let start = 0;
  function line() {
    const end = result.indexOf('\n', start);
    if (end < 0) throw new Error('Incomplete debugger response.');
    const text = result.slice(start, end);
    start = end + 1;
    return text;
  }
  const [step, offset, next, count, dicts, depth, remaining, width, matrix, color, failure] =
    Array.from({length: 11}, line);
  const stack = line().split('\t').slice(0, -1), hit = line() === '1';
  const calls = Array.from({length: +depth}, () => {
    const [at, index, length, name] = line().split('\t');
    return {at: +at, index, length, name};
  });
  const scopes = [];
  for (let i = 0; i < +dicts; i++) {
    const [name, ...entries] = line().split('\t');
    scopes.push(name.startsWith('@') ? scopes[Number(name.slice(1))] : {name, entries});
  }
  return {svg: result.slice(start), step: +step, offset: +offset, next, count, dicts, depth,
    remaining, width, matrix, color, failure, stack, hit, calls, scopes};
}

const indices = line => line ? line.split(',').map(Number) : [];
function selection(api, query) {
  let matches;
  if (query.point) matches = indices(api.pickDrawing(...query.point));
  else if (query.offset !== undefined) matches = indices(api.findDrawings(query.offset));
  else matches = query.matches;
  if (!matches.length) return {matches};
  const active = query.active ?? 0;
  const index = matches[active];
  const result = api.describeDrawing(index, query.all ? [...matches].sort((a,b) => a-b).join(',') : String(index));
  let start = 0;
  function row() {
    const end = result.indexOf('\n', start);
    if (end < 0) throw new Error('Incomplete drawing response.');
    const fields = result.slice(start,end).split('\t');
    start = end + 1;
    return fields;
  }
  const [offset,step,afterStep,occurrence,operator,path,style,count] = row();
  const calls = Array.from({length: +count}, () => {
    const [at,name] = row();
    return {at: +at, name};
  });
  const overlay = result.slice(start);
  if (overlay.length > 4000000) throw new Error('Selection exceeds the preview limit.');
  return {matches,active,index,offset:+offset,step:+step,afterStep:+afterStep,occurrence:+occurrence,
    operator,path:indices(path),style:indices(style),calls,overlay,all:!!query.all};
}

self.onmessage = async ({data}) => {
  try {
    const api = await (renderer ??= load(data.engine));
    if (data.query) return self.postMessage({selection:selection(api,data.query)});
    const {x,y,width,height} = data.options;
    const run = data.trace ? api.traceSvg : api.inspectSvg;
    const result = run(data.source, data.step, data.resume, data.stops.join(','), x,y,width,height);
    if (data.trace) {
      const first = result.indexOf('\n');
      self.postMessage({...unpack(result.slice(first + 1)), drawings:+result.slice(0, first)});
    } else self.postMessage(unpack(result));
  } catch (error) {
    self.postMessage({error: error.message || 'Debug execution failed.'});
  }
};
