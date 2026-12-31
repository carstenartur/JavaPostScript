package io.github.carstenartur.postscript.imageio;

import java.io.IOException;
import javax.imageio.IIOException;

/**
 * Metadata-only estimate for importing a whole document (page zero) or a
 * single one-based page into ImageJ. Document page count is -1 if unknown.
 * Estimates cover only the retained RGB pixel arrays, not peak memory.
 */
public record ImportPlan(int dpi, int page, int width, int height, int documentPages) {
    static ImportPlan inspect(PostScriptReader reader, int dpi, int page) throws IOException {
        return inspect(reader, dpi, page, false);
    }

    static ImportPlan inspect(PostScriptReader reader, int dpi, int page, boolean virtual) throws IOException {
        var param = reader.getDefaultReadParam();
        param.setDpi(dpi);
        int count = reader.getNumImages(false);
        if (count == 0) throw new IIOException("No pages declared");
        int last = count < 0 ? PostScriptReader.MAX_PAGES : count;
        if (page < 0 || page > last) throw new IllegalArgumentException("Expected 0 or a page from 1 to " + last);
        var size = reader.pageSize(param);
        var plan = new ImportPlan(dpi, page, size.width, size.height, count);
        if (!virtual && plan.stackBytes() > PostScriptReader.PIXELS * Integer.BYTES) {
            throw new IIOException("Stack too large. Select one page or lower the resolution.");
        }
        return plan;
    }

    /** ImageJ stores a packed RGB pixel in one int. */
    public long bytesPerPage() {
        return (long) width * height * Integer.BYTES;
    }

    /** Returns -1 for an all-pages import with no declared page count. */
    public long stackBytes() {
        if (page > 0) return bytesPerPage();
        return documentPages < 0 ? -1 : bytesPerPage() * documentPages;
    }
}
