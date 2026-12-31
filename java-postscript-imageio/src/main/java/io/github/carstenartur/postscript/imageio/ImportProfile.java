// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.render.Java2DClipPathResolver;
import io.github.carstenartur.postscript.render.Java2DDctDecoder;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.Viewport;
import io.github.carstenartur.postscript.render.Java2DRenderer;

record ImportProfile(int bytes, int pages, long pixels, int steps, boolean paper) {
    static final ImportProfile IMAGE_IO = new ImportProfile(PostScriptReader.MAX_BYTES,
            PostScriptReader.MAX_PAGES, PostScriptReader.PIXELS, 2_000_000, false);

    static final ImportProfile ISOLATED = new ImportProfile(IMAGE_IO.bytes, IMAGE_IO.pages,
            IMAGE_IO.pixels, IMAGE_IO.steps, true);

    static ImportProfile trusted(boolean large) {
        boolean paper = !Boolean.getBoolean("postscript.fiji.hires");
        return large
                ? new ImportProfile(16_000_000, 2048, 100_000_000L, 120_000_000, paper)
                : new ImportProfile(IMAGE_IO.bytes, IMAGE_IO.pages, IMAGE_IO.pixels, 20_000_000, paper);
    }

    boolean large() { return pixels > IMAGE_IO.pixels; }

    Java2DRenderer renderer(int dpi) {
        if (!paper) return new Java2DRenderer(dpi / 72.0, pixels);
        return new Java2DRenderer(dpi / 72.0, pixels, Java2DRenderer.StrokeCoverage.PREVIEW,
                Java2DRenderer.ScanConversion.JAVA2D, large() ? 600_000_000L : pixels);
    }

    Interpreter engine() {
        return new Interpreter(steps, new Java2DFontMetrics(paper), bytes, 4_000_000, 2_000_000,
                new Java2DDctDecoder(), null, null, new Java2DClipPathResolver());
    }

    Viewport bounds(Viewport box) {
        if (!paper) return box;
        double x = Math.floor(box.x()), y = Math.floor(box.y());
        return new Viewport(x, y, Math.ceil(box.x() + box.width()) - x, Math.ceil(box.y() + box.height()) - y);
    }
}
