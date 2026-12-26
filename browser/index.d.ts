export interface RenderOptions {
  width: number;
  height: number;
  x?: number;
  y?: number;
  /** Integer operation budget from 1 to 1,000,000. */
  budget?: number;
  /** Explicit PostScript font names mapped to local sfnt bytes. */
  fonts?: Record<string, Uint8Array>;
}
export interface Renderer {
  renderSvg(source: string | Uint8Array, options: RenderOptions): string;
}
export function renderSvg(source: string | Uint8Array, options: RenderOptions): string;
export function createWasmRenderer(source?: string | ArrayBuffer | ArrayBufferView): Promise<Renderer>;
