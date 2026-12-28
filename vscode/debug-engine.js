import * as vm from './engine/debug/postscript.js';

export function load(engine) {
  if (engine !== 'js') throw Error('This panel only runs JavaScript');
  return vm;
}
