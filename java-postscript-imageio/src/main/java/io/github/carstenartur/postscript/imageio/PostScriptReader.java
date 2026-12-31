package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.document.desktop.DocumentImageReader;
import io.github.carstenartur.postscript.eps.EpsContainer;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import javax.imageio.IIOException;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;

/** Bounded source snapshot, with a fresh interpreter for every requested page. */
public final class PostScriptReader extends DocumentImageReader {
    static final int MAX_BYTES = 8_000_000;
    static final int MAX_PAGES = 256;
    static final long PIXELS = 40_000_000;
    private static final ImageTypeSpecifier ARGB =
            ImageTypeSpecifier.createFromBufferedImageType(BufferedImage.TYPE_INT_ARGB);
    private byte[] data;
    private EmbeddedPreview preview = EmbeddedPreview.NONE;
    private PostScriptMetadata metadata;
    private int count = -1;

    ImportProfile profile;
    private Viewport printArea;

    void printArea(Viewport area) { printArea = area; }

    Viewport printArea() throws IOException {
        inspect();
        return printArea == null ? metadata.bounds() : printArea;
    }

    PostScriptReader(PostScriptReaderSpi origin) { this(origin, ImportProfile.IMAGE_IO); }

    PostScriptReader(PostScriptReaderSpi origin, ImportProfile profile) {
        super(origin);
        this.profile = profile;
    }

    @Override public void setInput(Object input, boolean forward, boolean ignore) {
        super.setInput(input, forward, ignore);
        data = null;
        preview = EmbeddedPreview.NONE;
        metadata = null;
        printArea = null;
        count = -1;
    }

    @Override public void dispose() {
        setInput(null);
        super.dispose();
    }

    private void inspect() throws IOException {
        if (input == null) throw new IllegalStateException("No ImageInputStream");
        if (metadata != null) return;
        var stream = (ImageInputStream) input;
        var bytes = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        stream.mark();
        try {
            for (int n; (n = stream.read(chunk, 0, Math.min(chunk.length, profile.bytes() + 1 - bytes.size()))) >= 0;) {
                if (n == 0 || bytes.size() + n > profile.bytes()) throw new IIOException("PS input limit");
                bytes.write(chunk, 0, n);
            }
        } finally {
            stream.reset();
        }
        byte[] snapshot = bytes.toByteArray();
        try {
            byte[] program = snapshot;
            EmbeddedPreview embedded = EmbeddedPreview.NONE;
            boolean wrapped = EpsContainer.isDos(snapshot);
            if (wrapped) {
                var container = EpsContainer.parse(snapshot, profile.bytes());
                program = container.postScript().copyOf(snapshot);
                embedded = EmbeddedPreview.extract(container, snapshot);
            }
            Header header = Header.parse(program, profile);
            if (wrapped && !header.metadata().isEps()) {
                throw new IIOException("Missing EPSF header in DOS EPS");
            }
            metadata = header.metadata();
            count = header.pages();
            data = program;
            preview = embedded;
        } catch (IllegalArgumentException ex) {
            throw new IIOException("Invalid PostScript header", ex);
        }
    }

    @Override public int getNumImages(boolean search) throws IOException {
        if (search && seekForwardOnly) throw new IllegalStateException("Forward-only input");
        inspect();
        if (count < 0 && search) return countPages(profile.engine());
        return count;
    }

    int replayCount(ImportPlan plan) throws IOException {
        inspect();
        if (count >= 0) return count;
        return countPages(profile.engine(printArea(), plan.dpi(), plan.width(), plan.height()));
    }

    private int countPages(io.github.carstenartur.postscript.Interpreter engine) throws IOException {
        int[] total = {0};
        try {
            engine.renderPagesStreaming(new ByteArrayInputStream(data), page -> {
                if (++total[0] > profile.pages()) throw new IllegalArgumentException("Page limit");
            });
            count = total[0];
        } catch (RuntimeException ex) {
            throw new IIOException("Cannot count PostScript pages", ex);
        }
        return count;
    }

    private void check(int index) throws IOException {
        inspect();
        if (index < minIndex || index >= profile.pages() || (count >= 0 && index >= count)) {
            throw new IndexOutOfBoundsException("Page " + index);
        }
    }

    @Override public PostScriptReadParam getDefaultReadParam() { return new PostScriptReadParam(); }
    @Override public IIOMetadata getStreamMetadata() { return null; }
    @Override public PostScriptMetadata getImageMetadata(int index) throws IOException {
        check(index);
        return metadata;
    }
    @Override public Iterator<ImageTypeSpecifier> getImageTypes(int index) throws IOException {
        check(index);
        return List.of(ARGB).iterator();
    }
    private Dimension size(Java2DRenderer renderer, Viewport bounds)
            throws IIOException {
        try {
            int w = renderer.pixelExtent(bounds.width()), h = renderer.pixelExtent(bounds.height());
            if ((long) w * h > profile.pixels() || w > 65535 || h > 65535) throw new IIOException("Raster limit");
            return new Dimension(w, h);
        } catch (IllegalArgumentException ex) {
            throw new IIOException("Invalid raster extent", ex);
        }
    }

    // Same outward rounding and raster limits as read(), without running PostScript.
    Dimension pageSize(PostScriptReadParam param) throws IOException {
        return size(profile.renderer(param.getDpi()), printArea());
    }

    @Override public int getWidth(int index) throws IOException {
        return size(profile.renderer(72), getImageMetadata(index).bounds()).width;
    }
    @Override public int getHeight(int index) throws IOException {
        return size(profile.renderer(72), getImageMetadata(index).bounds()).height;
    }

    /** A copy of the embedded TIFF stream, or an empty array if absent. */
    public byte[] getTiffPreview(int index) throws IOException {
        check(index);
        return preview.tiffBytes();
    }

    /** A copy of the embedded Windows Metafile, or an empty array if absent. */
    public byte[] getWmfPreview(int index) throws IOException {
        check(index);
        return preview.wmfBytes();
    }

    @Override public boolean readerSupportsThumbnails() { return true; }

    @Override public int getNumThumbnails(int index) throws IOException {
        check(index);
        return preview.hasTiff() ? 1 : 0;
    }

    private EmbeddedPreview thumbnail(int index, int thumbnail) throws IOException {
        check(index);
        if (thumbnail != 0 || !preview.hasTiff()) {
            throw new IndexOutOfBoundsException("Thumbnail " + thumbnail);
        }
        return preview;
    }

    @Override public int getThumbnailWidth(int index, int thumbnail) throws IOException {
        return thumbnail(index, thumbnail).dimensions().width;
    }

    @Override public int getThumbnailHeight(int index, int thumbnail) throws IOException {
        return thumbnail(index, thumbnail).dimensions().height;
    }

    @Override public BufferedImage readThumbnail(int index, int thumbnail) throws IOException {
        var embedded = thumbnail(index, thumbnail);
        clearAbortRequest();
        processThumbnailStarted(index, thumbnail);
        var image = embedded.read();
        if (abortRequested()) processReadAborted();
        else {
            processThumbnailProgress(100);
            processThumbnailComplete();
        }
        return image;
    }

    // A virtual stack owns this immutable snapshot after the original stream closes.
    byte[] programSnapshot() throws IOException {
        inspect();
        return data.clone();
    }

    io.github.carstenartur.postscript.RasterImage raster(int page, int placement) throws IOException {
        check(page - 1);
        if (placement < 1) throw new IIOException("Image numbers start at one");
        try {
            var model = profile.engine().renderPageStreaming(new ByteArrayInputStream(data), page);
            int found = 0;
            for (var drawing : model.drawings()) {
                if (drawing.raster() != null && ++found == placement) return drawing.raster();
            }
            throw new IIOException("Raster placements on page " + page + ": " + found);
        } catch (RuntimeException e) {
            throw new IIOException("Cannot extract page " + page, e);
        }
    }

    // Single-pass path for ImageJ. Do not retain the interpreter's page models.
    void visitPages(int dpi, java.util.function.Consumer<BufferedImage> sink) throws IOException {
        inspect();
        var renderer = profile.renderer(dpi);
        var box = printArea();
        try {
            var dimensions = size(renderer, box);
            long pixels = (long) dimensions.width * dimensions.height;
            int[] seen = {0};
            profile.engine(box, dpi, dimensions.width, dimensions.height).renderPagesStreaming(new ByteArrayInputStream(data), page -> {
                if (++seen[0] > profile.pages() || pixels * seen[0] > profile.pixels()) {
                    throw new IllegalArgumentException("Stack limit");
                }
                sink.accept(renderer.render(page, box));
            });
            if (seen[0] == 0 || count >= 0 && count != seen[0]) {
                throw new IIOException("Unexpected page count");
            }
        } catch (RuntimeException ex) {
            throw new IIOException("Cannot import PostScript stack", ex);
        }
    }

    @Override public BufferedImage read(int index, ImageReadParam param) throws IOException {
        check(index);
        if (seekForwardOnly) minIndex = index;
        clearAbortRequest();
        int dpi = resolution(param);
        var renderer = profile.renderer(dpi);
        var bounds = printArea();
        var dimensions = size(renderer, bounds);
        int w = dimensions.width, h = dimensions.height;
        if (param == null) param = getDefaultReadParam();
        var src = new Rectangle();
        var dst = new Rectangle();
        var out = param.getDestination();
        var extent = layout(param, w, h, ARGB, profile.pixels(), src, dst);
        processImageStarted(index);
        BufferedImage image;
        try {
            var page = profile.engine(bounds, dpi, w, h)
                    .renderPageStreaming(new ByteArrayInputStream(data), index + 1);
            image = renderer.render(page, bounds);
        } catch (RuntimeException e) {
            if (count < 0 && "missing page".equals(e.getMessage())) throw new IndexOutOfBoundsException(index);
            throw new IIOException("Unable to render PostScript page " + index, e);
        }
        int dx = param.getSourceXSubsampling(), dy = param.getSourceYSubsampling();
        if (out == null && dst.equals(new Rectangle(w, h)) && dx == 1 && dy == 1) {
            out = image;
        } else {
            if (out == null) out = ARGB.createBufferedImage(extent.width, extent.height);
            for (int y = 0; y < dst.height && !abortRequested(); y++) {
                for (int x = 0; x < dst.width; x++) {
                    out.setRGB(dst.x + x, dst.y + y, image.getRGB(src.x + x * dx, src.y + y * dy));
                }
            }
        }
        if (abortRequested()) processReadAborted();
        else {
            processImageProgress(100);
            processImageComplete();
        }
        return out;
    }
}
