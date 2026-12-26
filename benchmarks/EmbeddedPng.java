package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import io.github.carstenartur.postscript.RasterImage;
import java.util.Arrays;
import java.util.Random;

/** Persistent encoder timing, excluding fixture construction and checksums. */
public final class EmbeddedPng {
    private EmbeddedPng() {}
    public static void main(String[] args) {
        for (var format : RasterImage.Format.values()) {
            int width = 2051, height = 32;
            var samples = new byte[width * height * format.components()];
            new Random(215).nextBytes(samples);
            var image = new RasterImage(width, height, format, samples, Matrix.identity(), width * height);
            var drawing = Drawing.image(image, new Color(.2, .4, .6), null);
            for (int i = -20; i < 40; i++) {
                long start = System.nanoTime();
                byte[] png = RasterPng.encode(drawing);
                long elapsed = System.nanoTime() - start;
                if (i >= 0) System.out.println(format + " " + elapsed + " " + Arrays.hashCode(png));
            }
        }
    }
}
