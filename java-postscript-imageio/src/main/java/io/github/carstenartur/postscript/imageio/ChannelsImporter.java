// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import ij.IJ;
import ij.ImagePlus;
import ij.ImageStack;
import ij.gui.GenericDialog;
import ij.io.OpenDialog;
import ij.plugin.PlugIn;
import io.github.carstenartur.postscript.RasterImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.IIOException;

/** Import actual component samples. ImageJ packed RGB does not carry an editable alpha channel. */
public final class ChannelsImporter implements PlugIn {
    @Override public void run(String arg) {
        String path = new OpenDialog("Open trusted PS or EPS", arg).getPath();
        if (path == null) return;
        var dialog = new GenericDialog("PS channels");
        dialog.addMessage("Trusted files only. Image 0 renders RGBA. Positive numbers select native rasters.");
        dialog.addNumericField("Page", 1, 0);
        dialog.addNumericField("Image", 0, 0);
        dialog.addNumericField("Resolution (dpi, RGBA only)", 72, 0);
        dialog.showDialog();
        if (dialog.wasCanceled()) return;
        try {
            open(Path.of(path), integer(dialog), integer(dialog), integer(dialog)).show();
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException ex) {
            IJ.handleException(ex);
        }
    }

    private static int integer(GenericDialog dialog) {
        double n = dialog.getNextNumber();
        if (n != (int) n) throw new IllegalArgumentException("Enter whole numbers");
        return (int) n;
    }

    public static ImagePlus open(Path path, int page, int placement, int dpi) throws IOException {
        if (page < 1 || placement < 0) throw new IIOException("Invalid page or image");
        return PostScriptImporter.withReader(path, reader -> {
            String title = path.getFileName() + " page " + page;
            ImagePlus result;
            if (placement == 0) {
                var param = reader.getDefaultReadParam();
                param.setDpi(dpi);
                var image = reader.read(page - 1, param);
                int w = image.getWidth(), h = image.getHeight();
                var stack = new ImageStack(w, h);
                int[] row = new int[w];
                String[] names = {"Red", "Green", "Blue", "Alpha"};
                for (int c = 0; c < names.length; c++) {
                    int shift = c == 3 ? 24 : (2 - c) * 8;
                    byte[] samples = new byte[w*h];
                    for (int y = 0; y < h; y++) {
                        image.getRGB(0,y,w,1,row,0,w);
                        for (int x = 0; x < w; x++) samples[y*w+x] = (byte) (row[x] >>> shift);
                    }
                    stack.addSlice(names[c], samples);
                }
                result = new ImagePlus(title, stack);
                var cal = result.getCalibration();
                cal.setUnit("inch");
                cal.pixelWidth = cal.pixelHeight = 1.0 / dpi;
                result.setProperty("Info", "RGBA8 at " + dpi + " dpi, alpha 0 transparent to 255 opaque"
                        + "\nPage " + page + "\nBounds " + reader.getImageMetadata(page - 1).bounds());
            } else {
                var raster = reader.raster(page, placement);
                result = new ImagePlus(title + " image " + placement, planes(raster));
                result.setProperty("Info", "Decoded " + raster.format() + "\nPage " + page
                        + "\nPlacement " + placement + "\nImage to page " + raster.imageToPage()
                        + "\nInterpolate " + raster.interpolate());
            }
            return result;
        });
    }

    private static ImageStack planes(RasterImage raster) {
        var labels = switch (raster.format()) {
            case GRAY8 -> new String[]{"Gray"};
            case MASK8 -> new String[]{"Mask"};
            case RGB8 -> new String[]{"Red","Green","Blue"};
            case RGBA8 -> new String[]{"Red","Green","Blue","Alpha"};
            case CMYK8 -> new String[]{"Cyan","Magenta","Yellow","Black"};
        };
        var stack = new ImageStack(raster.width(), raster.height());
        var bytes = raster.sampleView();
        for (int c = 0; c < labels.length; c++) {
            byte[] samples = new byte[raster.width()*raster.height()];
            for (int i = 0; i < samples.length; i++) samples[i] = bytes.get(i*labels.length+c);
            stack.addSlice(labels[c], samples);
        }
        return stack;
    }
}
