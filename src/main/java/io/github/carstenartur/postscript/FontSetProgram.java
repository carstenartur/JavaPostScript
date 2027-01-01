package io.github.carstenartur.postscript;

/** An indexed glyph program owned by a decoded FontSet (PLRM §5.8.1). */
interface FontSetProgram {
    int fontType();
    FontMetricsProvider.Glyph glyph(int index,boolean outlines,Runnable tick);

    static boolean indexed(int type){return type==2||type==14||type==42;}
}
