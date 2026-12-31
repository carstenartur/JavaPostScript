// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import ij.VirtualStack;
import ij.process.ImageProcessor;
import io.github.carstenartur.postscript.render.Viewport;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import javax.imageio.IIOException;

/** Replaying the prefix preserves definitions, graphics state and cross-page dependencies. */
final class ReplayStack extends VirtualStack {
    private final byte[] program;
    private final Viewport bounds;
    private final Color background;
    private final int dpi;
    private final int capacity;
    private final ImportProfile profile;
    private final LinkedHashMap<Integer, ImageProcessor> cache = new LinkedHashMap<>(4, 0.75f, true);

    ReplayStack(PostScriptReader reader, ImportPlan plan, Color background) throws IOException {
        super(plan.width(), plan.height(), reader.replayCount(plan), "rgb");
        profile = reader.profile;
        if (getSize() < 1 || getSize() > profile.pages()) throw new IIOException("Invalid page count");
        program = reader.programSnapshot();
        bounds = reader.getImageMetadata(0).bounds();
        this.background = background;
        dpi = plan.dpi();
        capacity = (int) Math.min(3, 64L * 1024 * 1024 / plan.bytesPerPage());
    }

    @Override public String getSliceLabel(int index) { return "Page " + index; }
    @Override public void deleteSlice(int index) { throw new UnsupportedOperationException("Duplicate before editing"); }

    @Override public synchronized ImageProcessor getProcessor(int index) {
        if (index < 1 || index > getSize()) throw new IllegalArgumentException("Invalid page");
        var existing = cache.get(index);
        if (existing != null) return existing.duplicate();
        try {
            var page = profile.engine(bounds, dpi, getWidth(), getHeight())
                    .renderPageStreaming(new ByteArrayInputStream(program), index);
            var renderer = profile.renderer(dpi);
            var result = PostScriptImporter.rgb(renderer.render(page, bounds), background);
            if (capacity > 0) {
                if (cache.size() >= capacity) cache.pollFirstEntry();
                cache.put(index, result.duplicate());
            }
            return result;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Unable to replay page " + index, e);
        }
    }
}
