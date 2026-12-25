package io.github.carstenartur.postscript;
/** Font advances in glyph-space units (1000 units per em for standard fonts). */
@FunctionalInterface
public interface FontMetricsProvider {
    default java.util.List<GraphicsModel.Segment> outline(String fontName,String text) {
        throw new IllegalArgumentException("unsupported font outlines: "+fontName);
    }
    GraphicsModel.Point advance(String fontName,String text);
}
