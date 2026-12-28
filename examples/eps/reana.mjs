// Give the adapter a Blob obtained by the authenticated workflow file client.
// It receives neither credentials nor a workflow URL.
export function previewEps(blob, image, failed, {fonts}={}) {
  if (blob.size > 16 * 1024 * 1024) throw RangeError('EPS preview exceeds 16 MiB');
  const worker = new Worker(new URL('./reana-worker.mjs',import.meta.url),{type:'module'});
  let closed = false, url;
  const timer = setTimeout(()=>fail(Error('EPS preview timed out')),5000);
  function stop() {
    clearTimeout(timer);
    worker.terminate();
  }
  function dispose() {
    if (closed) return;
    closed = true;
    stop();
    if (url) {
      if (image.src === url) image.removeAttribute('src');
      URL.revokeObjectURL(url);
    }
  }
  function fail(error) {
    if (closed) return;
    dispose();
    failed(error);
  }
  worker.onerror = event => fail(Error(event.message));
  worker.onmessage = ({data}) => {
    if (closed) return;
    stop();
    if (data.error) return fail(Error(data.error));
    url = URL.createObjectURL(new Blob([data.svg],{type:'image/svg+xml'}));
    image.src = url;
    image.decode().catch(fail);
  };
  blob.arrayBuffer().then(buffer=>{
    if (!closed) worker.postMessage({bytes:new Uint8Array(buffer),fonts},[buffer]);
  }).catch(fail);
  return dispose;
}
