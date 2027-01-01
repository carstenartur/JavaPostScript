package io.github.carstenartur.postscript;

/**
 * Font advances in glyph-space units (1000 units per em for standard fonts).
 *
 * PLRM §5.4 and Figs. 5.6–5.7 distinguish the glyph displacement from its outline and describe
 * both writing modes.
 */
@FunctionalInterface
public interface FontMetricsProvider {
    /** Whether this provider can measure a standard face. Partial providers should override this. */
    default boolean supportsStandardFont(String name){return true;}
    /** Marks a font whose charpath outlines cannot be enumerated by PostScript programs. */
    default boolean protectedOutlines(String fontName){return false;}
    /** Map a known name to the face's own character map for painting and measurement. */
    default String glyphText(String fontName,String glyphName,String unicode){return unicode;}
    /** Request separate glyph marks for device pixel positioning. */
    default boolean individualGlyphs(){return false;}
    default java.util.List<GraphicsModel.Segment> outline(String fontName,String text) {
        throw new IllegalArgumentException("unsupported font outlines: "+fontName);
    }
    GraphicsModel.Point advance(String fontName,String text);
    /** Host-specific decoder for bounded Type 42 sfnt data. Glyph coordinates are em-normalized. */
    default EmbeddedFont embeddedTrueType(byte[] sfnt){throw new IllegalArgumentException("unsupported: embedded TrueType provider");}
    /** Select a face in an explicitly supplied TrueType collection. */
    default EmbeddedFont embeddedTrueType(byte[] sfnt,int face){if(face!=0)throw new IllegalArgumentException("invalidfont: collection face index");return embeddedTrueType(sfnt);}
    @FunctionalInterface interface EmbeddedFont {
        Glyph glyph(int index,boolean outline);
        default Glyph rasterGlyph(int index,int pixelsPerEm){return glyph(index,true);}
        default boolean hasVerticalMetrics(){return false;}
        /** PLRM §5.4. Providers with a second set of metrics override this method. */
        default Glyph verticalGlyph(int index,boolean outline){return glyph(index,outline);}
    }
    record Glyph(GraphicsModel.Point advance,java.util.List<GraphicsModel.Segment> path){
        public Glyph {path=java.util.List.copyOf(path);}
    }
}
