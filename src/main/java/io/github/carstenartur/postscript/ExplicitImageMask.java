package io.github.carstenartur.postscript;

import java.util.function.IntSupplier;

/** Aligned ImageType 3 stencil. Pixel masks share the data sample width. */
record ExplicitImageMask(int interleave, IntSupplier source, boolean inverted) {
    boolean perPixel() { return interleave == 1; }

    byte opacity(int sample) {
        return (sample != 0) == inverted ? (byte) 255 : 0;
    }

    void readRow(byte[] rgba, int row, int width, IntSupplier data, Runnable tick) {
        IntSupplier input = interleave == 2 ? data : source;
        int packed = 0;
        for (int x = 0; x < width; x++) {
            if ((x & 7) == 0) {
                tick.run();
                packed = input.getAsInt();
            }
            rgba[4 * (row * width + x) + 3] = opacity(packed & (128 >> (x & 7)));
        }
    }
}
