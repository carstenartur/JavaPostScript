// SPDX-License-Identifier: MIT
// Shared by syntax checks, the web editor and the desktop hover provider.
// The scanner never evaluates PostScript or follows a source-supplied link.
import {lex} from './language.js';
import {entries,revision} from './engine/operator-catalog.js';
import {gloss} from './operator-glossary.js';

const root='https://github.com/carstenartur/JavaPostScript/blob/'+revision+'/';
const manual='https://www.adobe.com/jp/print/postscript/pdfs/PLRM.pdf';
const byName=new Map();
for (const item of entries) {
  if (!byName.has(item.name)) byName.set(item.name,[]);
  byName.get(item.name).push(item);
}

function profile(value) {
  const match=/^(?:LEVEL_)?([123])$/.exec(value);
  return match?Number(match[1]):0;
}

// Track only short, direct definitions at execution depth zero. Brace bodies
// are deferred. They can be called in a different dictionary environment.
// Discard inferred definitions at operations that can replace the environment.
function directDefinition([first,middle,last]) {
  if (last?.word==='bind' && middle?.kind==='procedure' ||
      last?.word==='load' && middle?.literal) return first;
  if (['number','string','procedure','name'].includes(last?.kind) ||
      ['true','false','null'].includes(last?.word)) return middle;
}

function* scan(source) {
  let depth=0;
  const bindings=new Map(), scopes=[[]], recent=[null,null,null];
  function remember(item) {
    recent.shift();
    recent.push(item);
  }
  for (const token of lex(source,byName)) {
    const {start,end,kind}=token;
    if (!kind) continue;
    const word=source.slice(start,end);
    if (kind==='comment') {
      if (/^%%Begin(Data|Binary|Preview|Document)\b/.test(word)) break;
      continue;
    }
    if (token.problem || (kind!=='string' && /[\x00-\x08\x0b\x0e-\x1f\x7f-\x9f]/.test(word))) break;
    if (word==='{') {depth++;continue;}
    if (word==='}') {
      if (!depth) break;
      if (!--depth) remember({kind:'procedure'});
      continue;
    }
    const literal=kind==='name' && !word.startsWith('//');
    const name=kind==='name'?word.slice(literal?1:2):word;
    if (kind==='string') {
      if (word.startsWith('<~')) yield {start,end,name:'ASCII85 string',minimum:2,syntax:true};
    } else if (kind!=='number' && !literal) {
      const immediate=kind==='name';
      yield {start,end,name,depth,immediate,definition:depth?undefined:bindings.get(name)};
      if (['currentfile','eexec','setobjectformat','cvx','cvn','StartData'].includes(name)) break;
    }
    if (depth) continue;
    if (word==='def') {
      const key=directDefinition(recent);
      if (key?.literal) {
        scopes.at(-1).push([key.name,bindings.get(key.name)]);
        bindings.set(key.name,key.start);
      }
    } else {
      if (word==='begin') scopes.push([]);
      if (word==='end' && scopes.length>1) {
        for (const [key,previous] of scopes.pop().reverse()) {
          if (previous===undefined) bindings.delete(key);
          else bindings.set(key,previous);
        }
      }
      if (['restore','cleardictstack','exec','store','undef'].includes(word)) {
        scopes.length=1;
        scopes[0]=[];
        bindings.clear();
      }
    }
    remember({word,name,kind,literal,start});
  }
}

// Diagnostics concern spellings, not proof of dynamic name resolution. Do not
// flag literal probes (/shfill where), dead procedure bodies, or clear shadows.
export function levelHints(source,value) {
  const level=profile(value), items=[];
  if (!level) return items;
  for (const t of scan(source)) {
    const entry=byName.get(t.name)?.[0];
    let message;
    if (level===1 && (t.syntax||t.immediate))
      message=(t.immediate?'Immediate name lookup':t.name)+' needs Level 2 syntax.';
    else if (!t.depth && t.definition===undefined && entry && (!entry.level || entry.level>level))
      message=entry.name+(entry.level?' is normally available from Level '+entry.level:' is a compatibility extension')
        +'. Check the actual binding in Level '+level+'.';
    if (message) items.push({start:t.start,end:t.end,severity:'info',message});
    if (items.length===100) break;
  }
  return items;
}

function reference(entry) {
  const [owner,line]=entry.java;
  const links=[];
  if (entry.page) links.push({label:'PLRM p. '+entry.page,href:manual+'#page='+(entry.page+14)});
  if (entry.review) links.push({label:'Review',href:root+'conformance/'+entry.review});
  if (entry.test) {
    const [id,kind,index]=entry.test;
    links.push({label:'Test · '+id,href:root+'src/browser/test/'+kind+'.tsv#L'+index});
  }
  const java={label:owner+'.java · '+line,href:root+'src/main/java/io/github/carstenartur/postscript/'+owner+'.java#L'+line};
  return {links,java,owner:entry.scope.startsWith('ProcSet.')?entry.scope:''};
}

export function operatorInfo(source,offset,level=0,paused) {
  if (!Number.isSafeInteger(offset)||offset<0||offset>source.length) return;
  for (const token of scan(source)) {
    if (token.start>offset) break;
    if (token.syntax || token.end<=offset && !(offset===source.length && token.end===offset)) continue;
    const {name,start,end}=token;
    const stopped=paused?.offset===start && name===paused.name && paused.binding;
    const builtIn=stopped==='systemdict'||stopped==='bound';
    const missing=stopped==='undefined';
    const here=stopped ? (builtIn||missing?undefined:paused.definition) : token.definition;
    const definition=Number.isSafeInteger(here)&&here>=0&&here<source.length ? here : undefined;
    if ((stopped&&!builtIn&&!missing) || definition!==undefined) {
      return {name,start,end,definition,origin:stopped?'Resolved in '+stopped:'Possible source definition',
        text:stopped?'This call resolves through the active dictionaries.':'This spelling has a preceding definition. Inspect the active binding at a pause.',
        references:[]};
    }
    const candidates=byName.get(name);
    if (!candidates) return missing?{name,start,end,origin:'Undefined',text:'No binding in the active dictionaries.',references:[]}:undefined;
    const first=candidates[0], selected=profile(level);
    const availability=first.level?'Level '+first.level+'+':'Compatibility extension';
    const origin=missing?'Undefined here · '+availability:builtIn?stopped+' · '+availability:
      selected && (!first.level || first.level>selected) ? availability+' · check binding':
      first.level?'Standard spelling · '+availability:availability;
    const help=gloss(name);
    return {start,end,name,origin,...help,
      text:help?.text || (first.scope.startsWith('ProcSet.')?'Look up this entry in its procedure set.':'Inspect the documented variants and tested examples.'),
      references:candidates.map(reference)};
  }
}
