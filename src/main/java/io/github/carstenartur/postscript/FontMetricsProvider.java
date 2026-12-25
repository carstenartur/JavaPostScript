package io.github.carstenartur.postscript;
/** Font advances in glyph-space units (1000 units per em for standard fonts). */
@FunctionalInterface
public interface FontMetricsProvider {
    GraphicsModel.Point advance(String fontName,String text);
}
