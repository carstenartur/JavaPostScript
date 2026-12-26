package io.github.carstenartur.postscript;

/** Font advances in glyph-space units (1000 units per em for standard fonts). */
@FunctionalInterface
public interface FontMetricsProvider {
    default java.util.List<GraphicsModel.Segment> outline(String fontName,String text) {
        throw new IllegalArgumentException("unsupported font outlines: "+fontName);
    }
    GraphicsModel.Point advance(String fontName,String text);
    /** Host-specific decoder for bounded Type 42 sfnt data. Glyph coordinates are em-normalized. */
    default EmbeddedFont embeddedTrueType(byte[] sfnt){throw new IllegalArgumentException("unsupported: embedded TrueType provider");}
    @FunctionalInterface interface EmbeddedFont {
        Glyph glyph(int index,boolean outline);
    }
    record Glyph(GraphicsModel.Point advance,java.util.List<GraphicsModel.Segment> path){
        public Glyph {path=java.util.List.copyOf(path);}
    }
}
