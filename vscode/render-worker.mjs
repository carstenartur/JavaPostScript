import {renderSvg} from '../browser/index.js';

self.onmessage = ({data:{id,source,options}}) => {
  try {
    self.postMessage({id,svg:renderSvg(source,options)});
  } catch (error) {
    self.postMessage({id,error:error.message});
  }
};
