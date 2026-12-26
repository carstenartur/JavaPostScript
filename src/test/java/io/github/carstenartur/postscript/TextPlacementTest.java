package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TextPlacementTest {
    private static final String FACE="""
        /Times-Roman findfont dup length 1 add dict copy
        dup /Metrics << /A 620 /B [15 650] /C [20 10 620 0] >> put
        /Revised exch definefont 1000 scalefont setfont
        """;
    private static Interpreter interpreter(boolean individual){
        return new Interpreter(100000,new Java2DFontMetrics(individual));
    }
    @Test void metricOverridesAgreeAcrossTextOperators(){
        for(boolean separate:List.of(false,true)){
            var ps=interpreter(separate);
            assertEquals(List.of(1890d,0d),ps.execute(FACE+"(ABC) stringwidth"));
            assertEquals(List.of(1890d,0d),ps.execute(FACE+"0 0 moveto (ABC) show currentpoint"));
            assertEquals(List.of(620d,0d),ps.execute(FACE+"0 0 moveto /A glyphshow currentpoint"));
            assertEquals(List.of(1890d,0d),ps.execute(FACE+"0 0 moveto (ABC) false charpath currentpoint"));
        }
    }
    @Test void typeOneClosePreservesRelativePosition(){
        var bytes=HexFormat.of().parseHex("8bf8880d8b8b15ef8b05099595150e");
        var glyph=Type1Outline.decode(bytes,100);
        assertEquals(new GraphicsModel.Move(new GraphicsModel.Point(110,10)),glyph.path().getLast());
    }
    @Test void useFaceSpecificBounds(){
        assertEquals(List.of(-281d),interpreter(false).execute("/Times-Roman findfont /FontBBox get 1 get"));
    }
    @Test void repeatedGlyphsShareDataButNotPlacement(){
        var page=interpreter(true).render(FACE+"0 0 moveto (AA) show");
        var a=page.drawings().getFirst();
        var b=page.drawings().getLast();
        assertSame(a.glyphOutline(),b.glyphOutline());
        var first=((GraphicsModel.Move)a.path().getFirst()).point();
        var second=((GraphicsModel.Move)b.path().getFirst()).point();
        assertEquals(620,second.x()-first.x(),1e-8);
        assertThrows(UnsupportedOperationException.class,()->a.glyphOutline().clear());
    }
    @Test void fractionalPositionsOnlySnapInPreview(){
        var page=interpreter(true).render("/Times-Roman 12 selectfont 0.1 2 moveto (X) show 16.4 2 moveto (X) show");
        var view=new Viewport(0,0,32,16);
        var image=new Java2DRenderer(1,512,Java2DRenderer.StrokeCoverage.PREVIEW).render(page,view);
        for(int y=0;y<16;y++)for(int x=0;x<16;x++)assertEquals(image.getRGB(x,y),image.getRGB(x+16,y));
        assertEquals(16.4,page.drawings().getLast().strokeMatrix().e());
    }
}
