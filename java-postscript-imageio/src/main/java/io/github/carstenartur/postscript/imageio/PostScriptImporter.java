package io.github.carstenartur.postscript.imageio;

import ij.IJ;
import ij.ImagePlus;
import ij.ImageStack;
import ij.gui.GenericDialog;
import ij.io.OpenDialog;
import ij.plugin.PlugIn;
import ij.process.ColorProcessor;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.stream.FileImageInputStream;

/** Optional ImageJ 1.x entry point. The ImageIO SPI has no ImageJ dependency. */
public final class PostScriptImporter implements PlugIn {
    @Override public void run(String arg) {
        String path = new OpenDialog("Open trusted PS or EPS", arg).getPath();
        if (path == null) return;
        var dialog = new GenericDialog("PostScript import");
        dialog.addMessage("Only open trusted programs. All pages will be interpreted.");
        dialog.addNumericField("Resolution (dpi)", 72, 0);
        dialog.showDialog();
        if (dialog.wasCanceled()) return;
        try {
            double dpi = dialog.getNextNumber();
            if (dpi != (int)dpi) throw new IllegalArgumentException("Enter whole dpi");
            open(Path.of(path), (int)dpi).show();
        } catch (IOException | IllegalArgumentException ex) {
            IJ.handleException(ex);
        }
    }

    public static ImagePlus open(Path path, int dpi) throws IOException {
        var reader = new PostScriptReader(new PostScriptReaderSpi());
        var param = reader.getDefaultReadParam();
        param.setDpi(dpi);
        var stack = new ImageStack();
        try (var stream = new FileImageInputStream(path.toFile())) {
            reader.setInput(stream);
            reader.visitPages(param.getDpi(), page -> {
                var rgb = new BufferedImage(page.getWidth(), page.getHeight(), BufferedImage.TYPE_INT_RGB);
                var graphics = rgb.createGraphics();
                try {
                    graphics.drawImage(page, 0, 0, Color.WHITE, null);
                } finally {
                    graphics.dispose();
                }
                stack.addSlice("Page " + (stack.getSize() + 1), new ColorProcessor(rgb));
            });
        } finally {
            reader.dispose();
        }
        var result = new ImagePlus(path.getFileName().toString(), stack);
        var calibration = result.getCalibration();
        calibration.setUnit("inch");
        calibration.pixelWidth = calibration.pixelHeight = 1.0 / dpi;
        return result;
    }
}
