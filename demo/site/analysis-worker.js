import {levelHints} from './operator-info.js';
import names from './engine/operators.js';
import { analyze, format } from './language.js';

const operators = new Set(names);
self.onmessage = ({data}) => {
  const {source,options} = data;
  try {
    if (source.length > 262144) throw new Error('Source exceeds the editor limit.');
    if (options) {
      const formatted = format(source,options);
      if (formatted.length > 262144) throw new Error('Formatted source exceeds the editor limit.');
      self.postMessage({formatted});
    } else self.postMessage({items:[...analyze(source,operators),...levelHints(source,data.level || 0)].slice(0,100)});
  } catch (error) {
    self.postMessage({error:error.message || 'Source analysis failed.'});
  }
};
