// The webview has no Node capabilities and can only ask to reveal a snapshot offset.
const host = acquireVsCodeApi();
let snapshot;
export function attach({version,snapshot:open}) {
  version.textContent = 'JavaPostScript · VS Code · local JavaScript engine';
  function receive({data}) {
    if (data?.type !== 'source' || typeof data.raw !== 'string') return;
    window.removeEventListener('message',receive);
    snapshot = data.raw;
    open({name:data.name,raw:snapshot});
  }
  window.addEventListener('message',receive);
  host.postMessage({type:'ready'});
}

export function reveal(raw,offset) {
  if (raw === snapshot && offset >= 0) host.postMessage({type:'reveal',offset});
}

// VS Code workers must originate from a blob. Each bundle is self-contained.
const scripts = new Map([
  ['./debug-worker.js','debug.bundle.js'],
  ['./analysis-worker.js','analysis.bundle.js'],
  ['./engine/worker.js','render.bundle.js']
]);
const loaded = new Map();
async function bundle(name) {
  const response = await fetch(new URL(name,import.meta.url));
  if (!response.ok) throw Error('Missing local worker');
  return new Blob([await response.arrayBuffer()],{type:'text/javascript'});
}
export function createWorker(path) {
  const name = scripts.get(path);
  if (!name) throw Error('Unexpected worker');
  let stopped = false, thread;
  const pending = [];
  const handle = {
    terminate() { stopped = true; pending.length = 0; thread?.terminate(); },
    postMessage(data) { if (thread) thread.postMessage(data); else if (!stopped) pending.push(data); }
  };
  if (!loaded.has(name)) loaded.set(name,bundle(name));
  loaded.get(name).then(script=>{
    if (stopped) return;
    const url = URL.createObjectURL(script);
    try { thread = new Worker(url,{type:'module'}); }
    finally { URL.revokeObjectURL(url); }
    thread.onmessage = event=>handle.onmessage?.(event);
    thread.onerror = event=>handle.onerror?.(event);
    for (const data of pending) thread.postMessage(data);
    pending.length = 0;
  }).catch(error=>{
    loaded.delete(name);
    if (!stopped) handle.onerror?.(error);
  });
  return handle;
}
