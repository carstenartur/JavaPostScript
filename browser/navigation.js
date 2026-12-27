// One navigator exclusively owns an already opened raster job in a worker.
// Use either the generated ES module or TeaVM's Wasm exports.
export function createRasterNavigator(vm, maxUnits = 0) {
  if (!Number.isSafeInteger(maxUnits) || maxUnits < 0 || maxUnits > 4_000_000)
    throw new RangeError('Invalid checkpoint allowance');
  let current = 0;
  let saved = 0;
  let closed = false;
  function check() {
    if (closed) throw new Error('Closed raster job');
  }
  function close() {
    if (closed) return;
    closed = true;
    vm.clearRasterPage();
  }
  return {
    select(page) {
      check();
      if (!Number.isSafeInteger(page) || page < 1 || page > 0x7fffffff)
        throw new RangeError('Invalid page number');
      try {
        // A backward seek already requires replay. Preserve the later position
        // only here, so ordinary forward navigation never pays a second replay.
        if (maxUnits && page < current && !saved && vm.pinRasterPage(maxUnits))
          saved = current;
        const status = vm.selectRasterPage(page);
        if (status === 3) saved = 0;
        current = page;
        return status;
      } catch (error) {
        close();
        throw error;
      }
    },
    drop() {
      check();
      if (saved) vm.dropRasterCheckpoint();
      saved = 0;
    },
    finish() {
      check();
      closed = true;
      return !!vm.finishRasterJob();
    },
    close
  };
}
