package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.postscript.render.Viewport;
import ij.IJ;
import ij.ImagePlus;
import ij.ImageStack;
import ij.io.OpenDialog;
import ij.plugin.PlugIn;
import ij.process.ColorProcessor;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.IIOException;
import javax.imageio.stream.FileImageInputStream;

/** Optional ImageJ 1.x / Fiji entry point. The ImageIO SPI has no ImageJ dependency. */
public final class PostScriptImporter implements PlugIn {
    @Override public void run(String arg) {
        boolean large = "large".equals(arg);
        String path = new OpenDialog("Open trusted PS or EPS", large ? "" : arg).getPath();
        if (path == null) return;
        try {
            var file = Path.of(path);
            ImagePlus image = withReader(file, ImportProfile.trusted(large, ""), reader -> {
                var plan = ImportDialog.choose(reader);
                return plan == null ? null : render(file, reader, plan.plan(), plan.virtual(), plan.background());
            });
            if (image != null) image.show();
        } catch (IOException | IllegalArgumentException ex) {
            IJ.handleException(ex);
        }
    }

    /** Inspect dimensions and retained pixel bytes without executing the program. */
    public static ImportPlan plan(Path path, int dpi, int page) throws IOException {
        return withReader(path, reader -> ImportPlan.inspect(reader, dpi, page));
    }

    /** Import all pages as a calibrated RGB stack on white. */
    public static ImagePlus open(Path path, int dpi) throws IOException {
        return open(path, dpi, 0);
    }

    /** Use a one-based page number for a single page or zero for all pages. */
    public static ImagePlus open(Path path, int dpi, int page) throws IOException {
        return open(path, dpi, page, false, Color.WHITE);
    }

    public static ImagePlus open(Path path, int dpi, int page, boolean virtual, Color background) throws IOException {
        return withReader(path, reader -> render(path, reader, ImportPlan.inspect(reader, dpi, page, virtual),
                virtual && page == 0, background));
    }

    /** Explicitly opt into the larger resource budget for one trusted page. */
    public static ImagePlus openLarge(Path path, int dpi, int page) throws IOException {
        return openLarge(path, dpi, page, null);
    }

    /** Explicit area in PostScript points (lower-left x, y, width, height). Null uses DSC. */
    public static ImagePlus openLarge(Path path, int dpi, int page, Viewport area) throws IOException {
        if (page < 1) throw new IllegalArgumentException("Select one page");
        return withReader(path, ImportProfile.trusted(true), reader -> {
            reader.printArea(area);
            return render(path, reader, ImportPlan.inspect(reader, dpi, page), false, Color.WHITE);
        });
    }

    @FunctionalInterface
    interface Operation<T> {
        T apply(PostScriptReader reader) throws IOException;
    }

    static <T> T withReader(Path path, Operation<T> operation) throws IOException {
        return withReader(path, ImportProfile.trusted(false), operation);
    }

    private static <T> T withReader(Path path, ImportProfile profile, Operation<T> operation) throws IOException {
        var reader = new PostScriptReader(new PostScriptReaderSpi(), profile);
        try (var stream = new FileImageInputStream(path.toFile())) {
            reader.setInput(stream);
            return operation.apply(reader);
        } finally {
            reader.dispose();
        }
    }

    private static ImagePlus render(Path path, PostScriptReader reader, ImportPlan plan,
            boolean virtual, Color background) throws IOException {
        if (background.getAlpha() != 255) throw new IIOException("Use PS channels for alpha");
        var stack = virtual ? new ReplayStack(reader, plan, background) : eager(reader, plan, background);
        var result = new ImagePlus(path.getFileName().toString(), stack);
        var calibration = result.getCalibration();
        calibration.setUnit("inch");
        calibration.pixelWidth = calibration.pixelHeight = 1.0 / plan.dpi();
        var meta = reader.getImageMetadata(0);
        result.setProperty("Info", (meta.isEps() ? "EPS" : "PostScript") + " at " + plan.dpi() + " dpi\n"
                + (plan.page() == 0 ? "All pages (" + stack.getSize() + ")" : "Page " + plan.page())
                + "\nCMYK " + (reader.profile.colors() == null ? "default" : "sampled 21-point table")
                + "\nLarge import " + reader.profile.large()
                + "\nSource bounds in points " + meta.bounds()
                + "\nPrint area in points " + reader.printArea()
                + "\nPixels " + plan.width() + " x " + plan.height() + "\nVirtual " + virtual
                + "\nRGB bytes per page " + plan.bytesPerPage()
                + "\nBackground " + String.format(java.util.Locale.ROOT, "#%06X", background.getRGB() & 0xffffff));
        return result;
    }

    private static ImageStack eager(PostScriptReader reader, ImportPlan plan, Color background) throws IOException {
        var stack = new ImageStack();
        if (plan.page() == 0) {
            reader.visitPages(plan.dpi(), page -> stack.addSlice("Page " + (stack.getSize() + 1), rgb(page, background)));
        } else {
            var param = reader.getDefaultReadParam();
            param.setDpi(plan.dpi());
            try {
                var image = reader.read(plan.page() - 1, param);
                stack.addSlice("Page " + plan.page(), rgb(image, background));
            } catch (IndexOutOfBoundsException ex) {
                throw new IIOException("Missing page " + plan.page(), ex);
            }
        }
        return stack;
    }

    // Both reader paths supply a fresh, packed TYPE_INT_ARGB surface. Flatten
    // it in place and transfer its pixels to ImageJ without a second full raster.
    static ColorProcessor rgb(BufferedImage page, Color background) {
        var graphics = page.createGraphics();
        try {
            graphics.setComposite(AlphaComposite.DstOver);
            graphics.setColor(background);
            graphics.fillRect(0, 0, page.getWidth(), page.getHeight());
        } finally {
            graphics.dispose();
        }
        var pixels = ((DataBufferInt) page.getRaster().getDataBuffer()).getData();
        return new ColorProcessor(page.getWidth(), page.getHeight(), pixels);
    }
}
