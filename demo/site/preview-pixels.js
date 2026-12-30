// The analyzer emits page-relative offsets. copyRasterBand restarts offsets
// at zero per strip. Both report a partial final block of up to eight words.
export function previewPixels(vm,width,height,analyze,operation) {
  const pixels = new Uint8ClampedArray(width * height * 4);
  const out = new DataView(pixels.buffer);
  let start = 0, offset = 0;
  function put(i,n,a,b,c,d,e,f,g,h) {
    if (i + start !== offset || n < 1 || n > 8) throw new Error('Invalid raster block.');
    let j = offset * 4;
    if (n === 8) {
      out.setUint32(j,a,true);    out.setUint32(j+4,b,true);
      out.setUint32(j+8,c,true);  out.setUint32(j+12,d,true);
      out.setUint32(j+16,e,true); out.setUint32(j+20,f,true);
      out.setUint32(j+24,g,true); out.setUint32(j+28,h,true);
    } else {
      const words = [a,b,c,d,e,f,g,h];
      for (let k=0; k<n; k++, j+=4) out.setUint32(j,words[k],true);
    }
    offset += n;
  }
  let analysis;
  if (analyze) {
    analysis = JSON.parse(vm.previewWithAnalysis(put));
  } else {
    // Match the original band geometry for comparisons and isolated paints.
    const maxRows = 96;
    for (let y=0; y<height; y+=maxRows) {
      const rows = Math.min(maxRows, height-y);
      start = y*width;
      if (operation == null) {
        vm.copyRasterBand(width,height,y,rows,put);
      } else {
        const bytes = vm.readOperationBand(operation,width,height,y,rows);
        if (bytes.length !== width*rows*4) throw new Error('Incomplete raster band.');
        for (let i=0; i<bytes.length; i++) pixels[4*start+i] = bytes.charCodeAt(i);
        offset += width*rows;
      }
    }
  }
  if (offset !== width * height) throw new Error('Incomplete preview.');
  return {pixels,analysis};
}
