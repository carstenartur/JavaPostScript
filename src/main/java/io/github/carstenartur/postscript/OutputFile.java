package io.github.carstenartur.postscript;

/** Byte destination for the PostScript file operators and encoding pipelines. */
interface OutputFile {
    boolean isOpen();
    default void prepareWrite() {}
    void write(int value);
    void flush();
    void close();
}
