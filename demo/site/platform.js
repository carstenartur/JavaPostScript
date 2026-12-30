import {connectLinks} from './links.js';
// Browser host. The extension provides its own implementation of this small boundary.
export function createWorker(path) {
  return new Worker(path,{type:'module'});
}
export function attach({version,...host}) {
  document.getElementById("openJobs").hidden = false;
  fetch('./engine/package.json').then(r=>r.json()).then(pkg=>{
    version.textContent = 'Render · npm ' + pkg.version + ' · Debug · Pages source build';
  });
  connectLinks(host);
}
export function reveal() {}
