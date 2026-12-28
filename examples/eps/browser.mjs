import assert from 'node:assert/strict';

export async function testPreview(page, origin) {
  await page.goto(origin + '/preview');
  const header = '%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 64 32\n';
  await page.evaluate(async header => {
    const { previewEps } = await import('/examples/eps/reana.mjs');
    const image = document.querySelector('img');
    window.errors = [];
    const failed = error => window.errors.push(error.message);

    // Simulate closing a file while its authenticated client is still reading it.
    const pending = Promise.withResolvers();
    const stale = new Blob(['old data']);
    stale.arrayBuffer = () => pending.promise;
    const cancel = previewEps(stale, image, failed);
    cancel();
    pending.reject(Error('Late read failure'));

    const eps = new Blob([header, '1 0 0 setrgbcolor 0 0 64 32 rectfill\n%%EOF\n']);
    window.dispose = previewEps(eps, image, failed);
  }, header);
  await page.waitForFunction(() => {
    if (window.errors.length) throw Error(window.errors.join(', '));
    const image = document.querySelector('img');
    return image.complete && image.naturalWidth > 0;
  });

  const result = await page.evaluate(async () => {
    const image = document.querySelector('img');
    await image.decode();
    const svg = await fetch(image.src);
    const context = document.createElement('canvas').getContext('2d');
    context.drawImage(image, 0, 0, 64, 32);
    const pixel = [...context.getImageData(32, 16, 1, 1).data];
    window.dispose();
    return {type: svg.headers.get('content-type'), pixel, src: image.getAttribute('src'), errors: window.errors};
  });
  assert.deepEqual(result, {type: 'image/svg+xml', pixel: [255, 0, 0, 255], src: null, errors: []});

  await page.evaluate(async () => {
    const { previewEps } = await import('/examples/eps/reana.mjs');
    const bad = new Blob(['1 add']);
    previewEps(bad, document.querySelector('img'), error => window.errors.push(error.message));
  });
  await page.waitForFunction(() => window.errors.length > 0);
  assert.deepEqual(await page.evaluate(() => window.errors), ['Expected EPS program header']);
  assert.equal(await page.getAttribute('img', 'src'), null);
  console.log('REANA SVG preview, cancellation, disposal and invalid header passed.');
}
