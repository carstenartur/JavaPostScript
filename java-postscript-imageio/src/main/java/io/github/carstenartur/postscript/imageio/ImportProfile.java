// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.SampledCmykTransform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import io.github.carstenartur.postscript.render.Java2DClipPathResolver;
import io.github.carstenartur.postscript.render.Java2DDctDecoder;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.Viewport;
import io.github.carstenartur.postscript.render.Java2DRenderer;

record ImportProfile(int bytes, int pages, long pixels, int steps, boolean paper, SampledCmykTransform colors) {
    static final ImportProfile IMAGE_IO = new ImportProfile(PostScriptReader.MAX_BYTES,
            PostScriptReader.MAX_PAGES, PostScriptReader.PIXELS, 2_000_000, false, null);

    static final ImportProfile ISOLATED = new ImportProfile(IMAGE_IO.bytes, IMAGE_IO.pages,
            IMAGE_IO.pixels, IMAGE_IO.steps, true, null);

    static ImportProfile trusted(boolean large) throws IOException {
        return trusted(large, System.getProperty("postscript.previewTable", ""));
    }

    static ImportProfile trusted(boolean large, String table) throws IOException {
        SampledCmykTransform colors = null;
        if (!table.isBlank()) {
            Path path = Path.of(table);
            if (!Files.isRegularFile(path)) throw new IOException("Expected a local CMYK table file");
            int length = 3 * 21 * 21 * 21 * 21;
            try (var stream = Files.newInputStream(path)) {
                byte[] samples = stream.readNBytes(length + 1);
                if (samples.length != length) throw new IOException("Expected a 21-point CMYK table");
                colors = new SampledCmykTransform(21, samples);
            }
        }
        boolean paper = !Boolean.getBoolean("postscript.fiji.hires");
        return large
                ? new ImportProfile(16_000_000, 2048, 100_000_000L, 120_000_000, paper, colors)
                : new ImportProfile(IMAGE_IO.bytes, IMAGE_IO.pages, IMAGE_IO.pixels, 20_000_000, paper, colors);
    }

    boolean large() { return pixels > IMAGE_IO.pixels; }

    Java2DRenderer renderer(int dpi) {
        if (!paper) return new Java2DRenderer(dpi / 72.0, pixels);
        return new Java2DRenderer(dpi / 72.0, pixels, Java2DRenderer.StrokeCoverage.PREVIEW,
                Java2DRenderer.ScanConversion.POLYGON, large() ? 600_000_000L : pixels);
    }

    Interpreter engine() { return engine(null); }

    Interpreter engine(Viewport bounds, int dpi, int width, int height) {
        return engine(paper ? new Interpreter.RasterDevice(bounds.x(), bounds.y(), dpi / 72.0, width, height) : null);
    }

    private Interpreter engine(Interpreter.RasterDevice device) {
        return new Interpreter(steps, new Java2DFontMetrics(paper), bytes, 4_000_000, 2_000_000,
                new Java2DDctDecoder(), colors, null, new Java2DClipPathResolver(),
                Interpreter.MaskSampling.HONOR_HINT, device);
    }

    Viewport bounds(Viewport box) {
        if (!paper) return box;
        double x = Math.floor(box.x()), y = Math.floor(box.y());
        return new Viewport(x, y, Math.ceil(box.x() + box.width()) - x, Math.ceil(box.y() + box.height()) - y);
    }
}
