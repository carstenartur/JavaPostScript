package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DFontMetrics;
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

    @Test void enlargedGrayImageBreaksCenterTiesTowardsNextSample(){
        var page=vm.render("2 2 8 [1 0 0 -1 0 2] <00ffff00> image");
        var image=new Java2DRenderer(1.5,16,Java2DRenderer.StrokeCoverage.PREVIEW)
                .render(page,new Viewport(0,0,2,2));
        assertEquals(0xff000000,image.getRGB(0,0));
        assertEquals(0xffffffff,image.getRGB(1,0));
        assertEquals(0xffffffff,image.getRGB(0,1));
        assertEquals(0xff000000,image.getRGB(1,1));
    }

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
    @Test void loweringTheLimitRetainsExistingStencilsButRejectsNewOnes(){
        var drawings=vm.render(BITMAP+"1 2 moveto (A) show 0 setcachelimit (ABB) show").drawings();
        assertEquals(4,drawings.size());
        var first=drawings.getFirst().raster().glyphPrototype();
        assertNotNull(first);
        assertSame(first,drawings.get(1).raster().glyphPrototype());
        assertNotSame(drawings.get(2).raster().glyphPrototype(),drawings.get(3).raster().glyphPrototype());
    }

    @Test void cacheStatusTracksTransformPairsAndReusesTranslatedMasks(){
        String use=BITMAP+"""
                /counts { cachestatus pop pop exch pop 4 2 roll pop pop } def
                0 0 moveto (A) show counts
                2 2 moveto 1 setgray (A) show counts
                2 2 scale (A) show counts
                """;
        // Keep the number of font/matrix pairs and the number of cached glyphs.
        assertEquals(List.of(1d,1d,1d,1d,2d,2d),vm.execute(use));
        assertEquals(List.of(0d,0d,0d,0d,0d,0d),vm.execute("0 setcachelimit "+use));
    }

    @Test void cacheStatusHonorsOperandLimit(){
        String ps="""
                << /MaxOpStack 8 >> setuserparams
                { 1 2 cachestatus } stopped
                { clear $error /errorname get /stackoverflow eq } { false } ifelse
                """;
        for(int level=2;level<=3;level++){
            var interpreter=vm.withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(true),interpreter.executeObjects(ps));
            assertEquals(List.of(true),interpreter.executeStreaming(ps));
        }
    }

    @Test void dualMetricsReuseOnlyEligibleMasks(){
        String dual=BITMAP.replace("8 8 setcachedevice","8 8 0 -16 4 8 setcachedevice2");
        String show="1 2 moveto (AA) show";
        var page=vm.render(dual+show);
        var first=page.drawings().getFirst().raster().glyphPrototype();
        assertNotNull(first);
        assertSame(first,page.drawings().getLast().raster().glyphPrototype());
        for(String program:List.of("0 setcachelimit "+dual,dual.replace("8 8 0 -16","8000 8000 0 -16"))){
            var uncached=vm.render(program+show);
            assertNotSame(uncached.drawings().getFirst().raster().glyphPrototype(),
                    uncached.drawings().getLast().raster().glyphPrototype());
        }
    }

    @Test void builderFailureRestoresColorAccessEvenWithoutCacheSpace(){
        String invalid=BITMAP.replace("setcachedevice","setcachedevice 0 setgray");
        var result=vm.executeObjects("0 setcachelimit "+invalid+
                "1 2 moveto { (A) show } stopped { clear $error /errorname get /undefined eq } if 1 setgray currentgray");
        assertEquals(List.of(true,1d),result);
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
    @Test void devicePrologRoundsHalfPixelTranslationsInDevicePrecision(){
        // Precision loss can move an entire drawing if a prolog rounds the
        // origin after scaling from its own coordinate system.
        for(int left:new int[]{117,189}){
            var device=new Interpreter.RasterDevice(left,0,300d/72,1000,1000);
            var raster=new Interpreter(100000,new PortableTrueType(),1000000,1000000,1000000,
                    null,null,null,null,Interpreter.MaskSampling.HONOR_HINT,device);
            String program="72 600 div dup neg scale 600 0 translate matrix currentmatrix 4 get round";
            assertEquals(List.of(left==117?-187d:-488d),raster.execute(program));
        }
    }

    @Test void deviceCoordinatesRoundTrip(){
        var device=new Interpreter.RasterDevice(10,20,2,100,80);
        var raster=new Interpreter(100000,new PortableTrueType(),1000000,1000000,1000000,
                null,null,null,null,Interpreter.MaskSampling.HONOR_HINT,device);
        assertEquals(List.of(0d,80d,20d,40d,0d,80d,10d,20d,60d,60d),raster.execute("""
            10 20 transform 10 20 matrix defaultmatrix transform
            matrix currentmatrix initmatrix setmatrix 10 20 transform clippath pathbbox
            """));
        assertThrows(IllegalArgumentException.class,()->new Interpreter.RasterDevice(0,0,Double.MIN_VALUE,1,1));
    }
    @Test void enlargedGlyphsMatchAcrossBands(){
        var page=vm.render(BITMAP+"1.1 2.1 moveto (AA) show");
        for(int scale:new int[]{8,16}){
            var renderer=new Java2DRenderer(scale,65536,Java2DRenderer.StrokeCoverage.PREVIEW);
            var full=renderer.render(page,VIEW);
            assertEquals(0xff000000,full.getRGB(3*scale/2,11*scale/2));
            for(int y:new int[]{0,3}){
                int height=y==0?3:5;
                var band=renderer.render(page,new Viewport(0,y,16,height));
                for(int row=0;row<band.getHeight();row++)for(int x=0;x<band.getWidth();x++)
                    assertEquals(full.getRGB(x,row+(8-y-height)*scale),band.getRGB(x,row));
            }
        }
    }
    @Test void reencodedDaggersKeepTheirWidths(){
        var host=new Interpreter(100000,new Java2DFontMetrics(true));
        assertEquals(List.of(10d,0d),host.execute("""
            /Times-Roman findfont dup length dict copy dup /Encoding 256 array
            dup 135 /dagger put dup 136 /daggerdbl put put
            /Reencoded exch definefont 10 scalefont setfont <8788> stringwidth
            """));
    }
    @Test void rectangularFrameResolvesOppositeEdgesInPageSpace(){
        var frame=vm.render("1 .945165 scale .77145 setlinewidth .387 1.2032 59.25 11.109 rectstroke");
        var image=new Java2DRenderer(1,1000,Java2DRenderer.StrokeCoverage.PREVIEW)
                .render(frame,new Viewport(0,0,61,12));
        assertEquals(188,image.getRGB(3,0)>>>24);
        assertEquals(188,image.getRGB(3,10)>>>24);
        assertEquals(68,image.getRGB(3,11)>>>24);
    }
    @Test void greekNamesDoNotOverrideTheLatinMicroSign(){
        assertEquals("\u00b5",HostGlyphs.text("mu"));
        assertEquals("\u03bb",HostGlyphs.text("lambda"));
    }
    @Test void integralDeviceExtentDoesNotGainAnExtraPixel(){
        for(int dpi:new int[]{300,600,1200}){
            var renderer=new Java2DRenderer(dpi/72.0,6000000,Java2DRenderer.StrokeCoverage.PREVIEW);
            assertEquals(500*(dpi/300),renderer.pixelExtent(120));
            assertEquals(500*(dpi/300)+1,renderer.pixelExtent(120.001));
            assertEquals(1,renderer.pixelExtent(.001));
        }
    }
    @Test void svgGlyphReuseSeparatesPaintAndPlacement(){
        var page=vm.render(BITMAP+"1 2 moveto (AA) show 1 0 0 setrgbcolor (A) show");
        var svg=new io.github.carstenartur.postscript.render.SvgRenderer().render(page,VIEW);
        var images=java.util.regex.Pattern.compile("base64,([^\"]+)").matcher(svg)
                .results().map(m->m.group(1)).toList();
        assertEquals(3,images.size());
        assertEquals(images.get(0),images.get(1));
        assertNotEquals(images.get(0),images.get(2));
        assertTrue(svg.contains("5.0 3.0)"));
    }
    @Test void reusedSvgStyleTracksStrokeAndFillChanges(){
        var page=vm.render("""
            2 setlinewidth 3 {0 0 moveto 1 1 lineto stroke} repeat
            [2 3] 1 setdash 0 0 moveto 1 1 lineto stroke
            2 {0 0 2 2 rectfill} repeat
            1 0 0 setrgbcolor 0 0 2 2 rectfill
            """);
        var svg=new io.github.carstenartur.postscript.render.SvgRenderer().render(page,VIEW);
        assertEquals(4,svg.split("stroke-width=",-1).length-1);
        assertEquals(1,svg.split("stroke-dasharray=",-1).length-1);
        assertEquals(3,svg.split("fill-rule=",-1).length-1);
        assertTrue(svg.contains("rgb(100.0%,0.0%,0.0%)"));
    }
}
