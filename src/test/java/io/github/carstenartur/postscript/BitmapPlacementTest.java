package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BitmapPlacementTest {
    private static final String BITMAP="""
        /F 10 dict dup begin /FontType 3 def
        /FontMatrix [.125 0 0 .125 0 0] def /FontBBox [0 0 8 8] def
        /Encoding 256 array dup 65 /A put def
        /BuildChar {pop pop 32 0 0 0 8 8 setcachedevice
            8 8 true [1 0 0 -1 0 8] <ffffffffffffffff> imagemask} bind def
        end definefont setfont
        """;
    private static final Viewport VIEW=new Viewport(0,0,16,8);
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());
    private final Java2DRenderer preview=new Java2DRenderer(1,128,Java2DRenderer.StrokeCoverage.PREVIEW);

    @Test void glyphPhasesRetainOriginalCoordinates(){
        var page=vm.render(BITMAP+"1.1 2.1 moveto (AA) show 9.35 2.4 moveto (A) show");
        var first=page.drawings().getFirst().raster();
        var last=page.drawings().getLast().raster();
        assertNotNull(first.glyphPrototype());
        assertSame(first.glyphPrototype(),last.glyphPrototype());
        assertEquals(9.35,last.glyphOrigin().x(),1e-8);
        assertEquals(2.4,last.imageToPage().f()-1,1e-8);
        var image=preview.render(page,VIEW);
        assertEquals(255,image.getRGB(1,5)>>>24);
        assertEquals(image.getRGB(1,5),image.getRGB(5,5));
        assertEquals(188,image.getRGB(9,5)>>>24);
        assertEquals(68,image.getRGB(10,5)>>>24);
        assertEquals(0,image.getRGB(9,4)>>>24);
    }
    @Test void cachedStencilUsesCurrentPaint(){
        var page=vm.render(BITMAP+"1 2 moveto (A) show 1 0 0 setrgbcolor (A) show");
        var image=preview.render(page,VIEW);
        assertEquals(0xff000000,image.getRGB(1,5));
        assertEquals(0xffff0000,image.getRGB(5,5));
    }
    @Test void ordinaryMasksDoNotSnapToTextGrid(){
        var page=vm.render("1.5 2.5 translate 8 8 true [8 0 0 -8 0 8] <ffffffffffffffff> imagemask");
        assertNull(page.drawings().getFirst().raster().glyphOrigin());
        var image=preview.render(page,VIEW);
        assertEquals(64,image.getRGB(1,5)>>>24);
        assertEquals(64,image.getRGB(2,4)>>>24);
    }
    @Test void thinAxisAlignedStrokesCoverOneSubpixel(){
        var image=preview.render(vm.render(".2 setlinewidth 3 1 moveto 3 7 lineto stroke"),VIEW);
        int total=0;
        for(int x=0;x<16;x++)total+=image.getRGB(x,4)>>>24;
        assertEquals(68,total);
    }
    @Test void legacyPrologsDetectColor(){
        assertEquals(List.of(3d),vm.execute("statusdict /processcolors get exec"));
    }
}
