package io.github.carstenartur.postscript;

/**
 * Optional JPEG decoding port. The interpreter validates the frame and limits before invoking it.
 *
 * PLRM §3.13.3 (DCTDecode) defines the filter boundary. ITU-T T.81, Annex B defines JPEG frame
 * and scan syntax.
 */
@FunctionalInterface
public interface DctDecoder {
    /** Return tightly packed, row-major 8-bit components; colorTransform is -1 (default), 0 or 1. */
    byte[] decode(byte[] jpeg,int width,int height,int components,int colorTransform);
}
