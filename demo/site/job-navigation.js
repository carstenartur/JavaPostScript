// One cursor per file. Cached RGBA hits in the UI never move this cursor.
export function jobNavigator(vm) {
  let current = 0, saved = 0, resumable = true;
  function select(number) {
    const status = vm.trySelectRasterPage(number);
    if (status === 3) saved = 0;
    if (status >= 0) {
      current = number;
      // A loop may begin midway through a job. Once an output cannot
      // resume, skip further speculative selections for this worker.
      if (!vm.canAdvanceRasterJob()) resumable = false;
    }
    return status >= 0;
  }
  return (number, preceding) => {
    if (!Number.isInteger(number) || number < 1 || number > 10000)
      throw new Error('Invalid page number.');
    // Pinning hands off the live VM. Do this only when we must replay anyway.
    if (number < current && !saved && vm.pinRasterPage(1_000_000)) saved = current;
    // On a long forward jump, keep the page just before the target in the
    // image cache. Never trade a direct checkpoint restore for a replay.
    if (preceding && resumable && current && number > current + 8 && number !== saved) {
      if (!select(number-1)) return false;
      preceding(number-1);
    }
    return select(number);
  };
}
