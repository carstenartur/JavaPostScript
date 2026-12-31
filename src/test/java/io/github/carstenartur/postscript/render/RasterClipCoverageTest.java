package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.LanguageLevel;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** PLRM §7.5.1. A clip uses the coverage of a fill, even when it clips an image. */
class RasterClipCoverageTest {
    private static final String RECT="2.5 2.5 moveto 7.5 2.5 lineto 7.5 7.5 lineto 2.5 7.5 lineto closepath ";
    private static final String SAMPLE="1 1 8 [1 0 0 -1 0 1] {<00>} image";
    private static final String IMAGE="10 10 scale "+SAMPLE;
    private static final Viewport BOX=new Viewport(0,0,10,10);

    private static Interpreter interpreter(int level){
        var vm=new Interpreter(100000);
        return level==0?vm:vm.withLanguageLevel(LanguageLevel.of(level));
    }

    private static Java2DRenderer preview(Java2DRenderer.ScanConversion conversion,double scale){
        return new Java2DRenderer(scale,1000000,Java2DRenderer.StrokeCoverage.PREVIEW,conversion);
    }

    private static boolean ink(BufferedImage image,int x,int y){
        return (image.getRGB(x,y)>>>24)>0;
    }

    @Test void imagesUseCentersAndExplicitClipsUseWholePixels(){
        for(int level=0;level<=3;level++)for(var mode:Java2DRenderer.ScanConversion.values()){
            var vm=interpreter(level);
            var renderer=preview(mode,1);
            var clipped=renderer.render(vm.renderStreaming(RECT+"clip newpath "+IMAGE),BOX);
            var direct=renderer.render(vm.render("2.5 2.5 translate 5 5 scale "+SAMPLE),BOX);
            var fill=renderer.render(vm.render(RECT+"fill"),BOX);
            for(int y=0;y<10;y++)for(int x=0;x<10;x++){
                boolean center=x>=2&&x<7&&y>=2&&y<7;
                boolean touched=x>=2&&x<8&&y>=2&&y<8;
                assertEquals(center,ink(direct,x,y));
                assertEquals(touched,ink(fill,x,y));
                assertEquals((level==0?center:touched)?0xff000000:0,clipped.getRGB(x,y));
            }
        }
    }

    @Test void independentlyRasterizeClipsBeforeIntersectingThem(){
        var vm=interpreter(3);
        String strips="2.1 1 .2 8 rectclip 2.7 2 .2 6 rectclip ";
        var page=vm.render(strips+IMAGE);
        for(var mode:Java2DRenderer.ScanConversion.values()){
            var marked=preview(mode,1).render(page,BOX);
            for(int y=0;y<10;y++)for(int x=0;x<10;x++)
                assertEquals(x==2&&y>=2&&y<8,ink(marked,x,y));
        }
        // clippath, like a vector export, still consumes page geometry.
        var clip=page.drawings().getFirst().clip();
        assertEquals(2.7,((GraphicsModel.Move)clip.path().getFirst()).point().x());
        assertEquals(2.1,((GraphicsModel.Move)clip.parent().path().getFirst()).point().x());
    }

    @Test void preserveWindingAndDoNotMarkCoincidentOrDegenerateBoundaries(){
        var vm=interpreter(2);
        String outer="1 1 moveto 9 1 lineto 9 9 lineto 1 9 lineto closepath ";
        var hole=vm.render(outer+RECT+"eoclip newpath "+IMAGE);
        var solid=vm.render(outer+RECT+"clip newpath "+IMAGE);
        var canceled=vm.render(RECT+RECT+"eoclip newpath "+IMAGE);
        var line=vm.render("2.5 2.5 moveto 6.5 7.5 lineto clip newpath "+IMAGE);
        for(var mode:Java2DRenderer.ScanConversion.values()){
            var renderer=preview(mode,1);
            var a=renderer.render(hole,BOX);
            var b=renderer.render(solid,BOX);
            var c=renderer.render(canceled,BOX);
            var d=renderer.render(line,BOX);
            for(int y=0;y<10;y++)for(int x=0;x<10;x++){
                boolean inside=x>=1&&x<9&&y>=1&&y<9;
                boolean inHole=x>=3&&x<7&&y>=3&&y<7;
                assertEquals(inside&&!inHole,ink(a,x,y));
                assertEquals(inside,ink(b,x,y));
                assertFalse(ink(c,x,y));
                assertFalse(ink(d,x,y));
            }
        }
    }

    @Test void slopedEdgesAndCurvesIncludePartialPixelsWithoutGrowingIntegerBounds(){
        var vm=interpreter(3);
        var triangle=vm.render("1 1 moveto 9 1 lineto 1 9 lineto clip newpath "+IMAGE);
        var circle=vm.render("5 5 3.25 0 360 arc closepath clip newpath "+IMAGE);
        for(var mode:Java2DRenderer.ScanConversion.values()){
            var renderer=preview(mode,1);
            var a=renderer.render(triangle,BOX);
            var b=renderer.render(circle,BOX);
            for(int y=0;y<10;y++)for(int x=0;x<10;x++){
                assertEquals(x>=1&&y<9&&x<=y,ink(a,x,y),"triangle "+x+","+y);
                int dx=Math.max(4-x,x-5),dy=Math.max(4-y,y-5);
                assertEquals(dx*dx+dy*dy<3.25*3.25,ink(b,x,y),"circle "+x+","+y);
            }
        }
    }

    @Test void bothRasterPathsAndStripReplayAgreeAtSixHundredDpi() throws IOException {
        var vm=interpreter(3);
        // 900 × 900 bypasses the small-page sampler. The two disjoint
        // strips overlap in a single column of device pixels.
        var view=new Viewport(0,0,108,108);
        var page=vm.render(".12 .12 scale 2.1 0 .2 900 rectclip 2.7 0 .2 900 rectclip 0 0 900 900 rectfill");
        for(var mode:Java2DRenderer.ScanConversion.values()){
            var renderer=preview(mode,600d/72);
            var full=renderer.render(page,view);
            var out=new ByteArrayOutputStream();
            renderer.writeRgb(page,view,73,1000000,out);
            byte[] bytes=out.toByteArray();
            assertEquals(900*900*3,bytes.length);
            for(int y=0;y<900;y++)for(int x=1;x<=3;x++){
                assertEquals(x==2,ink(full,x,y));
                assertEquals(x==2?0:255,bytes[3*(900*y+x)]&255);
            }
        }
    }

    @Test void restoringTheClipDoesNotLeakItsMaskIntoLaterMarks(){
        var vm=interpreter(3);
        String program="""
                gsave 2.1 1 .2 8 rectclip 0 0 10 10 rectfill grestore
                1 0 0 setrgbcolor 8 0 2 10 rectfill
                """;
        for(var mode:Java2DRenderer.ScanConversion.values()){
            var image=preview(mode,1).render(vm.render(program),BOX);
            assertEquals(0xff000000,image.getRGB(2,5));
            assertEquals(0,image.getRGB(3,5));
            assertEquals(0xffff0000,image.getRGB(8,5));
        }
    }

    @Test void coverageRetainsGeometryAndCompatibleConstructorBehavior(){
        String program=RECT+"clip newpath "+IMAGE;
        var legacy=interpreter(0).render(program).drawings().getFirst().clip();
        var explicit=interpreter(1).render(program).drawings().getFirst().clip();
        assertTrue(explicit.pixelCoverage());
        assertFalse(legacy.pixelCoverage());
        assertEquals(legacy.path(),explicit.path());
        assertEquals(legacy.path().hashCode(),explicit.path().hashCode());
        assertFalse(new GraphicsModel.Clip(explicit.path(),false,null).pixelCoverage());
        assertThrows(UnsupportedOperationException.class,()->explicit.path().clear());
    }
}
