import {inspectEps, renderSvg} from '../../browser/index.js';

self.onmessage = ({data}) => {
  try {
    const {postScript, viewport} = inspectEps(data.bytes);
    const svg = renderSvg(postScript,{...viewport,budget:250_000,fonts:data.fonts});
    if (svg.length > 4_000_000) throw Error('Preview too large');
    self.postMessage({svg});
  } catch (error) {
    self.postMessage({error:error.message || 'Unsupported EPS'});
  }
};
