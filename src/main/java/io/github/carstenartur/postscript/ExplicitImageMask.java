package io.github.carstenartur.postscript;

import java.util.function.IntSupplier;

/** Separate, row-padded one-bit stencil for an aligned ImageType 3 image. */
record ExplicitImageMask(IntSupplier source, boolean inverted) {
    void readRow(byte[] rgba, int row, int width, Runnable tick) {
        int packed = 0;
        for (int x = 0; x < width; x++) {
            if ((x & 7) == 0) {
                tick.run();
                packed = source.getAsInt();
            }
            boolean one = (packed & (128 >> (x & 7))) != 0;
            rgba[4 * (row * width + x) + 3] = one == inverted ? (byte) 255 : 0;
        }
    }
}
