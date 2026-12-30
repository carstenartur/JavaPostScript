// A scan owns a separate interpreter. No page buffers cross this boundary.
// The caller treats rows as provisional until the trailer succeeds.
export function scanJob(options, update, finish) {
  const worker = new Worker('./job-worker.js',{type:'module'});
  const rows = [];
  let timer, closed = false, warnings = 0;
  function close() {
    closed = true;
    clearTimeout(timer);
    worker.terminate();
  }
  function done(error) {
    if (closed) return;
    close();
    finish(error ? undefined : rows,error);
  }
  function deadline() {
    clearTimeout(timer);
    timer = setTimeout(() => done('No scan progress for 120 seconds.'),120_000);
  }
  worker.onerror = () => done('Could not run the analysis worker.');
  worker.onmessage = ({data}) => {
    if (closed) return;
    if (data.error) return done(data.error);
    for (const page of data.batch) {
      if (page.number !== rows.length+1) return done('Out-of-order scan results.');
      if (page.findings.some(issue => issue.severity !== 'INFO')) warnings++;
      rows.push(page);
    }
    if (data.complete !== undefined) {
      done(rows.length && rows.length === data.complete ? undefined : 'Incomplete scan.');
    } else {
      deadline();
      update(rows,warnings);
    }
  };
  try {
    deadline();
    worker.postMessage({...options,scan:true});
  } catch (error) {
    close();
    throw error;
  }
  return close;
}
