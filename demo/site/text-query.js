// Run queries only in a disposable worker. A pathological user expression
// cannot occupy the UI thread. Return offsets instead of copying source text.
export function searchText(pages,query,regex,mode,limit=2000) {
  if (query.length>160) throw new Error('Use up to 160 characters.');
  if (mode==='find' && !query) throw new Error('Enter text to find.');
  const expression = query && new RegExp(regex ? query : query.replace(/[.*+?^${}()|[\]\\]/g,'\\$&'),'giu');
  const hits=[];
  for (const {number,text,heading,group} of pages) {
    if (!text) continue;
    if (!expression) {
      if (heading) hits.push({number,start:-1,end:-1,label:mode==='group' ? group : heading});
    } else {
      expression.lastIndex=0;
      const source=mode==='headings' ? heading : text;
      let match;
      while ((match=expression.exec(source))) {
        if (!match[0].length) throw new Error('Use a pattern that consumes text.');
        const label=mode==='group' ? (match[1] || match[0]).slice(0,96) : heading;
        const start=mode==='headings' ? -1 : match.index;
        hits.push({number,start,end:start+match[0].length,label});
        if (hits.length>=limit) return {hits,capped:true};
        if (mode!=='find') break;
      }
    }
    if (hits.length>=limit) return {hits,capped:true};
  }
  return {hits,capped:false};
}

if (typeof WorkerGlobalScope !== 'undefined' && self instanceof WorkerGlobalScope) {
  self.onmessage=({data:{pages,query,regex,mode}}) => {
    try { self.postMessage(searchText(pages,query,regex,mode)); }
    catch (error) {
      self.postMessage({error:error instanceof SyntaxError ? 'Invalid regular expression.' : error.message});
    }
  };
}
