package io.github.carstenartur.postscript;

/**
 * Byte destination for the PostScript file operators and encoding pipelines.
 *
 * PLRM §§3.8.1 and 3.13.1 describe writable files and filter targets. Flush and close are
 * distinct stream operations (§8.2).
 */
interface OutputFile {
    boolean isOpen();
    default void prepareWrite() {}
    void write(int value);
    void flush();
    void close();
}
