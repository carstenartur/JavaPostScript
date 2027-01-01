'use strict';

// Only the installed extension supplies HTML and URLs. Source travels by message.
function html(template,root,cspSource) {
  const policy = [
    "default-src 'none'", "base-uri 'none'", "form-action 'none'",
    "script-src "+cspSource, "style-src "+cspSource, "connect-src "+cspSource,
    "worker-src blob:", "img-src blob:"
  ].join('; ');
  return template
    .replace(/(<meta http-equiv="Content-Security-Policy" content=")[^"]+"/,
      (_,prefix)=>prefix+policy+'"')
    .replace(/href="((?:style|frame-history|operator-help|inspector)\.css)"/g,
      (_,file)=>'href="'+root+file+'"')
    .replace('src="app.js"', 'src="'+root+'app.js"')
    .replace('<option value="wasm">WebAssembly GC</option>', '')
    .replace('PostScript playground</h1>', 'PostScript debugger</h1>')
    .replace('Edit a program and render it locally in your browser. Shared links include your source.',
      'This is a local snapshot. Run to inspect it. Changes here stay in the panel.')
    .replaceAll('href="engine/', 'href="'+root+'engine/');
}

function selection(raw,offset) {
  if (!Number.isSafeInteger(offset) || offset < 0 || offset >= raw.length ||
      /\s/.test(raw[offset])) return;
  let end = offset+1;
  while (end < raw.length && end-offset < 256 && !/[\s()[\]{}<>/%]/.test(raw[end])) end++;
  return [offset,end];
}
module.exports = {html,selection};
