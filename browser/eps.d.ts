import type {RenderOptions, EpsOptions} from './index.js';
export function createEpsConverter(options?: {
  wasmSource?: string | ArrayBuffer | ArrayBufferView;
  cmykTable?: RenderOptions['cmykTable'];
}): Promise<(source: string | Uint8Array, options?: EpsOptions) => Uint8Array>;
