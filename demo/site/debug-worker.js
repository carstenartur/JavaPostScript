// Only the bounded PostScript interpreter sees source entered by a visitor.
let renderer, printerConfigured=false;
import {load} from './debug-engine.js';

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

// A cache stores serialized pauses, never live Java handles or mutable page objects.
// Drawing selection and profiling require the live recorder, so bypass it in those modes.
const pauses = new Map();
let identity, units = 0;
const maxUnits=2000000;
function cache(key, text) {
  if(text.length>maxUnits)return;
  units-=pauses.get(key)?.length ?? 0;
  pauses.delete(key);
  units+=text.length;
  pauses.set(key,text);
  while (pauses.size>24 || units>maxUnits) {
    const first=pauses.keys().next().value;
    units-=pauses.get(first).length;
    pauses.delete(first);
  }
}

function inspect(api,data) {
  const {x,y,width,height}=data.options;
  const level=data.level||0;
  const tag=JSON.stringify([level,x,y,width,height,data.source]);
  if(identity!==tag){
    units=0;
    pauses.clear();
    api.closeDebugger();
    identity=tag;
  }
  const exact=!data.trace && !data.profile && !data.stops.length && !data.watch && data.maxDepth<0;
  const previous=exact && pauses.get(data.step);
  const text=previous || api.sessionSvg(data.source,level,data.step,data.resume,data.stops.join(','),
    x,y,width,height,data.trace,data.profile?.trigger||'',data.profile?.argument||'',
    data.watch?.access||'NONE',data.watch?.key||'',data.maxDepth??-1);
  let start=0;
  function header(limit){
    const end=text.indexOf('\n',start);
    if(end<0||end-start>limit)throw Error('Invalid debugger header.');
    const result=JSON.parse(text.slice(start,end));
    start=end+1;
    return result;
  }
  const trace=header(256000);
  if(trace.version!==1)throw Error('Incompatible debugger. Reload this page.');
  trace.cached=!!previous;
  const profile=data.profile && header(2000000);
  const frame=unpack(text.slice(start));
  if(frame.svg.length>4000000)throw Error('Output exceeds the demo limit.');
  if(!previous && exact && !frame.failure && frame.step===data.step)cache(frame.step,text);
  if(profile){
    const {graphics,...report}=profile;
    report.svgBytes=new Blob([frame.svg]).size;
    return {...frame,trace,report,graphics,drawings:report.drawings};
  }
  return {...frame,trace,drawings:trace.marks};
}

self.onmessage = async ({data}) => {
  try {
    const api = await (renderer ??= load(data.engine));
    if(data.restart){
      identity=undefined;
      return;
    }
    if(data.printer && !printerConfigured){
      api.configurePrinter(...data.printer);
      printerConfigured=true;
    }
    if (data.query) return self.postMessage({selection:selection(api,data.query)});
    if (data.probe) return self.postMessage({result:JSON.parse(api.levelProbe(data.source,data.level))});
    if (data.debug) return self.postMessage(inspect(api,data));
    const {x,y,width,height} = data.options;
    if(data.level){
      if(data.profile || data.trace)return self.postMessage(inspect(api,data));
      const svg=api.renderSvgAtLevel(data.source,100000,x,y,width,height,'',0,'',false,data.level);
      return self.postMessage({svg});
    }
    if (data.profile) {
      const {trigger,argument} = data.profile;
      const result = api.profileSvg(data.source, data.step, data.resume, data.stops.join(','),
        x,y,width,height,data.trace,trigger,argument);
      const end = result.indexOf('\n');
      if (end < 0 || end > 2000000) throw new Error('Invalid profile response.');
      const {graphics,...report} = JSON.parse(result.slice(0,end));
      const frame = unpack(result.slice(end + 1));
      if (frame.svg.length > 4000000) throw new Error('Output exceeds the demo limit.');
      report.svgBytes = new Blob([frame.svg]).size;
      return self.postMessage({...frame,report,graphics,drawings:report.drawings});
    }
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
