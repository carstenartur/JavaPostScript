package io.github.carstenartur.postscript;

/** Optional host provider for a single bounded CCITT Group 4 strip. */
public interface FaxDecoder {
    /** Return MSB-first bytes with each scanline padded to the next byte. */
    byte[] group4(byte[] encoded,int columns,int rows,boolean blackIsOne);
}
