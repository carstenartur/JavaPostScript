import type {RenderOptions, EpsOptions} from './index.js';
export function createEpsConverter(options?: {
  wasmSource?: string | ArrayBuffer | ArrayBufferView;
  cmykTable?: RenderOptions['cmykTable'];
}): Promise<(source: string | Uint8Array, options?: EpsOptions) => Uint8Array>;
/** Map explicitly supplied URW Base 35 Latin OTF files to standard PostScript names. */
export function standardLatinFonts(files: Record<string, Uint8Array>): Record<string, Uint8Array>;
