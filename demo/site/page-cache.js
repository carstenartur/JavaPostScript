// One cache per opened file and rendering configuration. Keep only complete
// RGBA images and their bounded summaries. Never hold a VM or borrowed band.
export function pageCache(byteLimit = 16 * 1024 * 1024) {
  const pages = new Map();
  let bytes = 0;
  function remove(number) {
    const entry = pages.get(number);
    if (!entry) return;
    bytes -= entry.image.data.byteLength;
    pages.delete(number);
  }
  return {
    has(number) { return pages.has(number); },
    get(number) {
      const entry = pages.get(number);
      if (entry) {
        pages.delete(number);
        pages.set(number,entry);
      }
      return entry;
    },
    put(number,image,analysis) {
      remove(number);
      const size = image.data.byteLength;
      if (size > byteLimit) return;
      while (pages.size >= 8 || bytes + size > byteLimit) remove(pages.keys().next().value);
      pages.set(number,{image,analysis});
      bytes += size;
    }
  };
}
