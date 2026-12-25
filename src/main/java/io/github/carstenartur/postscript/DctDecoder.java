package io.github.carstenartur.postscript;

/** Optional JPEG decoding port. The interpreter validates the frame and limits before invoking it. */
@FunctionalInterface
public interface DctDecoder {
    /** Return tightly packed, row-major 8-bit components; colorTransform is -1 (default), 0 or 1. */
    byte[] decode(byte[] jpeg,int width,int height,int components,int colorTransform);
}
