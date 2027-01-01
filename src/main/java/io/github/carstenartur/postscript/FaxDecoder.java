package io.github.carstenartur.postscript;

/**
 * Optional host provider for a single bounded CCITT Group 4 strip.
 *
 * PLRM §3.13.3, Table 3.21 selects two-dimensional decoding for negative K. This port handles
 * Group 4 data as defined in ITU-T T.6 §2.
 */
public interface FaxDecoder {
    /** Return MSB-first bytes with each scanline padded to the next byte. */
    byte[] group4(byte[] encoded,int columns,int rows,boolean blackIsOne);
}
