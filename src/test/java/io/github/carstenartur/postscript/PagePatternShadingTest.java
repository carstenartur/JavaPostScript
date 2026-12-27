package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DClipPathResolver;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PagePatternShadingTest {
    private final Interpreter i=new Interpreter(100000,(name,text)->new GraphicsModel.Point(0,0),100000,1000,1000,null,null,null,new Java2DClipPathResolver());
    @Test void customCmykTransformPreserved() throws Exception {
        CmykColorTransform transform=(c,m,y,k)->new GraphicsModel.Color(.25,.5,.75);
        var interpreter=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,transform,null,new PortablePathResolver());
        var page=interpreter.render("<< /ShadingType 2 /ColorSpace /DeviceCMYK /Coords [0 0 20 0] /Function << /FunctionType 2 /Domain [0 1] /C0 [0 0 0 0] /C1 [1 0 0 0] /N 1 >> >> shfill");
        var shade=page.drawings().getFirst().shading();
        var sample=shade.raster(0,0,20,20,20,20,1000);
        assertEquals(64,sample.sample(0,0,0));assertEquals(128,sample.sample(0,0,1));assertEquals(191,sample.sample(0,0,2));
        String pdf=new String(new io.github.carstenartur.postscript.render.PdfRenderer().render(page,new io.github.carstenartur.postscript.render.Viewport(0,0,20,20)),java.nio.charset.StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/Subtype /Image"));assertFalse(pdf.contains("/ColorSpace /DeviceCMYK"));
    }
    @Test void orientationAndInitMatrix(){
        String setup="<< /PageSize [40 30] /Orientation 1 >> setpagedevice ";
        assertEquals(List.of(0.,1.,-1.,0.,30.,0.),i.execute(setup+"5 6 translate initmatrix matrix currentmatrix aload pop"));
        var p=i.render(setup+"0 0 moveto 10 0 lineto stroke");
        assertEquals(new GraphicsModel.PageSize(30,40),p.pageSize());
        assertEquals(new GraphicsModel.Point(30,0),((GraphicsModel.Move)p.drawings().getFirst().path().getFirst()).point());
        assertThrows(IllegalArgumentException.class,()->i.execute("<< /Orientation 4 >> setpagedevice"));
    }
    @Test void deviceAndClip(){
        var pages=i.renderPages("<< /PageSize [40 30] /NumCopies 2 >> setpagedevice 0 0 40 30 rectfill showpage << /PageSize [20 10] /NumCopies 1 >> setpagedevice 0 0 20 10 rectfill showpage");
        assertEquals(3,pages.size());assertEquals(new GraphicsModel.PageSize(40,30),pages.getFirst().pageSize());assertEquals(new GraphicsModel.PageSize(20,10),pages.getLast().pageSize());
        assertEquals(List.of(5.,5.,10.,10.),i.execute("0 0 10 10 rectclip 5 5 10 10 rectclip clippath pathbbox"));
        assertEquals(List.of(40.,30.),i.execute("<< /PageSize [40 30] >> setpagedevice currentpagedevice /PageSize get aload pop"));
    }
    private static String pattern(String paintType,String paint){
        return "/p << /PatternType 1 /PaintType "+paintType+" /TilingType 1 /BBox [0 0 4 4] /XStep 4 /YStep 4 /PaintProc {pop "+paint+" 0 0 2 4 rectfill} >> matrix makepattern def ";
    }
    @Test void coloredTiling(){
        String ps=pattern("1","1 0 0 setrgbcolor")+"/Pattern setcolorspace p setpattern 0 0 12 8 rectfill";
        var image=new Java2DRenderer(1,1000).render(i.render(ps),new Viewport(0,0,12,8));
        assertEquals(0xffff0000,image.getRGB(0,1));assertEquals(0,image.getRGB(3,1));assertEquals(0xffff0000,image.getRGB(4,1));assertEquals(0,image.getRGB(7,1));
    }
    @Test void uncoloredTilingAndRestore(){
        String ps=pattern("2","")+"[/Pattern /DeviceRGB] setcolorspace 0 1 0 p setcolor 0 0 8 8 rectfill";
        var image=new Java2DRenderer(1,1000).render(i.render(ps),new Viewport(0,0,8,8));
        assertEquals(0xff00ff00,image.getRGB(0,1));assertEquals(0,image.getRGB(3,1));
        assertThrows(IllegalArgumentException.class,()->i.render(pattern("2","1 setgray")+"[/Pattern /DeviceRGB] setcolorspace 0 1 0 p setcolor 0 0 8 8 rectfill"));
    }
    @Test void patternStrokeAndMask(){
        String ps=pattern("1","1 0 0 setrgbcolor")+"/Pattern setcolorspace p setpattern 2 setlinewidth 0 4 moveto 12 4 lineto stroke";
        var image=new Java2DRenderer(1,1000).render(i.render(ps),new Viewport(0,0,12,8));
        assertEquals(0xffff0000,image.getRGB(0,3));assertEquals(0,image.getRGB(3,3));assertEquals(0,image.getRGB(0,1));
        ps=pattern("1","1 0 0 setrgbcolor")+"/Pattern setcolorspace p setpattern 8 8 scale 2 1 true [2 0 0 -1 0 1] <80> imagemask";
        image=new Java2DRenderer(1,1000).render(i.render(ps),new Viewport(0,0,8,8));
        assertEquals(0xffff0000,image.getRGB(0,1));assertEquals(0,image.getRGB(4,1));
    }
    @Test void portableConvexClip(){
        var portable=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,null,new ConvexClipPathResolver());
        assertEquals(List.of(5.,5.,10.,10.),portable.execute("0 0 10 10 rectclip 5 5 10 10 rectclip clippath pathbbox"));
    }
    private static final String FUNCTION="/Function << /FunctionType 2 /Domain [0 1] /C0 [0] /C1 [1] /N 1 >>";
    @Test void axial(){
        var page=i.render("<< /ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 20 0] /BBox [0 0 20 10] "+FUNCTION+" >> shfill");
        assertEquals(1,page.drawings().size());assertNotNull(page.drawings().getFirst().shading());
        var image=new Java2DRenderer(1,1000).render(page,new Viewport(0,0,20,10));
        assertTrue((image.getRGB(2,5)&255)<60);assertTrue((image.getRGB(17,5)&255)>190);
    }
    @Test void sampledFunction(){
        var page=i.render("<< /ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 20 0] /BBox [0 0 20 10] /Function << /FunctionType 0 /Domain [0 1] /Range [0 1] /Size [3] /BitsPerSample 8 /DataSource <00FF00> >> >> shfill");
        var image=new Java2DRenderer(1,1000).render(page,new Viewport(0,0,20,10));
        assertTrue((image.getRGB(10,5)&255)>220);assertTrue((image.getRGB(1,5)&255)<60);
    }
    @Test void radial(){
        var page=i.render("<< /ShadingType 3 /ColorSpace /DeviceGray /Coords [10 10 0 10 10 10] /BBox [0 0 20 20] "+FUNCTION+" >> shfill");
        assertEquals(1,page.drawings().size());assertNotNull(page.drawings().getFirst().shading());
        assertNotNull(i.render("<< /ShadingType 3 /ColorSpace /DeviceGray /Coords [0 0 1 20 20 5] "+FUNCTION+" >> shfill").drawings().getFirst().shading());
    }
    @Test void calculatorRejectsUnboundedOrHostOperations(){
        String head="<< /ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 40 0] /Function << /FunctionType 4 /Domain [0 1] /Range [0 1] /Function ";
        assertThrows(IllegalArgumentException.class,()->i.render(head+"{ {} loop } >> >> shfill"));
        assertThrows(IllegalArgumentException.class,()->i.render(head+"{ (secret) (r) file } >> >> shfill"));
        var result=i.render(head+"{ dup mul } >> >> shfill").drawings().getFirst().shading();
        var fn=((ContinuousShading)result).function();
        assertEquals(.25,fn.component(.5,0),1e-10);
    }
    @Test void extendedGradientDoesNotSuppressHostColorCalls(){
        int[] calls={0};
        CmykColorTransform host=(c,m,y,k)->{
            calls[0]++;
            return GraphicsModel.Color.fromCmyk(c,m,y,k);
        };
        var function=new ContinuousShading.Exponential(List.of(0d,1d),List.of(),
                List.of(0d,0d,0d,0d),List.of(1d,0d,0d,0d),1);
        var shade=new ContinuousShading(2,"DeviceCMYK",List.of(0d,0d,0d,2d),
                List.of(0d,1d),true,true,function,GraphicsModel.Matrix.identity(),host);
        var reference=shade.raster(0,-1,8,4,8,4,32);
        assertEquals(32,calls[0]);
        var cached=new ContinuousShading(2,shade.colorSpace(),shade.coords(),shade.domain(),true,true,
                function,shade.matrix()).raster(0,-1,8,4,8,4,32);
        for(int y=0;y<4;y++)for(int x=0;x<8;x++)assertEquals(reference.rgb(x,y),cached.rgb(x,y));
    }
}
