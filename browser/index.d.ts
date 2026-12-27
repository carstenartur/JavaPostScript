export interface RenderOptions {
  width: number;
  height: number;
  x?: number;
  y?: number;
  /** Integer operation budget from 1 to 1,000,000. */
  budget?: number;
  /** RGB samples at grid^4 CMYK nodes, K changes fastest. Grid size 2–21. */
  cmykTable?: { grid: number; rgb: Uint8Array };
  /** ImageType 3 coverage only. The default honors the mask interpolation hint. */
  maskSampling?: 'honor' | 'nearest';
  /** Explicit PostScript font names mapped to local sfnt bytes. */
  fonts?: Record<string, Uint8Array>;
}
export interface Renderer {
  openRasterDocument(source: string | Uint8Array, options: RasterOptions): RasterDocument;
  renderSvg(source: string | Uint8Array, options: RenderOptions): string;
}
export function renderSvg(source: string | Uint8Array, options: RenderOptions): string;
export function createWasmRenderer(source?: string | ArrayBuffer | ArrayBufferView): Promise<Renderer>;

export interface RasterOptions {
  columns: number;
  rows: number;
  dpi?: number;
  budget?: number;
  /** Logical VM units, 0 disables the optional backward-seek checkpoint. */
  checkpointUnits?: number;
}
export interface RasterDocument {
  select(page: number): 'start' | 'resume' | 'repeat' | 'restore';
  readBand(top: number, count: number): Uint8Array;
  dropCheckpoint(): void;
  finish(): boolean;
  close(): void;
}
export function openRasterDocument(source: string | Uint8Array, options: RasterOptions): RasterDocument;
