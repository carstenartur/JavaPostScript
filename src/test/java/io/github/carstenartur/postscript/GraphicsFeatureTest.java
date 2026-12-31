package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.InkPlateRenderer;
import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Synthetic cross-operator probes for PLRM §§3.10, 4.3, 4.8–4.10. */
class GraphicsFeatureTest {
    private static final Viewport VIEW=new Viewport(0,0,20,20);
    private static final List<Double> UNIT=List.of(0d,1d);
    private static final List<Double> XY=List.of(0d,1d,0d,1d);
    private static final String GRADIENT="""
            << /ShadingType 2 /ColorSpace /DeviceGray /Coords [0 0 20 0]
               /Function << /FunctionType 0 /Domain [0 1] /Range [0 1]
               /Order 3 /Size [4] /BitsPerSample 8 /DataSource <00ffff00> >> >> shfill
            """;

    @Test void cubicInterpolationAndPdfPreserveTheOrder(){
        var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_3);
        for(var page:List.of(vm.render(GRADIENT),vm.renderStreaming(GRADIENT))){
            var shading=assertInstanceOf(ContinuousShading.class,page.drawings().getFirst().shading());
            var function=assertInstanceOf(ContinuousShading.Sampled.class,shading.function());
            assertEquals(3,function.order());
            assertEquals(.5,function.component(1.0/6,0));
            assertEquals(1,function.component(.5,0)); // clip after interpolation
            assertEquals(0,function.component(2,0));
            var pdf=new String(new PdfRenderer().render(page,VIEW),StandardCharsets.ISO_8859_1);
            assertTrue(pdf.contains("/Order 3 "));
        }
    }

    @Test void bicubicSurfaceUsesFirstInputFastestAndFallsBackOnShortAxes(){
        var bytes=new byte[]{0,0,-1,-1, 0,0,-1,-1, 0,0,0,0, 0,0,0,0};
        var grid=new ContinuousShading.SampledGrid(XY,UNIT,4,4,8,List.of(0d,3d,0d,3d),UNIT,bytes,3);
        // Centered derivatives across a 0,0,1,1 step yield 13/64 at t = 1/4.
        assertEquals(13d/64,grid.component(5d/12,0,0),1e-14);
        assertEquals(13d/128,grid.component(5d/12,.5,0),1e-14);
        var shortGrid=new ContinuousShading.SampledGrid(XY,UNIT,4,2,8,List.of(0d,3d,0d,1d),UNIT,
                new byte[]{0,0,-1,-1, 0,0,0,0},3);
        assertEquals(13d/256,shortGrid.component(5d/12,.75,0),1e-14);
        var constant=new ContinuousShading.Sampled(List.of(1d,1d),UNIT,2,8,List.of(1d,0d),UNIT,new byte[]{0,-1},3);
        assertEquals(1,constant.component(-10,0));
        assertThrows(IllegalArgumentException.class,()->new ContinuousShading.Sampled(UNIT,UNIT,1,8,UNIT,UNIT,bytes,2));
    }

    private static Interpreter raster(int level){
        return new Interpreter(100000,new PortableTrueType(),1000000,1000000,1000000,
                null,null,null,null,Interpreter.MaskSampling.HONOR_HINT,new Interpreter.RasterDevice(10,20,2,100,80))
                .withLanguageLevel(LanguageLevel.of(level));
    }

    @Test void aSingularInverseCannotReplaceTheDeviceTransform(){
        String program="""
                gsave 0 2 scale { 3 4 idtransform } stopped
                { clear $error /errorname get /undefinedresult eq } { clear false } ifelse
                grestore 1 1 dtransform 10 20 transform itransform
                """;
        for(int level=1;level<=3;level++){
            var vm=raster(level);
            var expected=List.of(true,2d,-2d,10d,20d);
            assertEquals(expected,vm.executeObjects(program));
            assertEquals(expected,vm.executeStreaming(program));
        }
    }

    @Test void stencilKeepsTheSpotPlateWhileOnlyOverprintPreservesCyan(){
        String program="""
                1 0 0 0 setcmykcolor 0 0 20 20 rectfill
                /p << /PatternType 1 /PaintType 2 /TilingType 1 /BBox [0 0 6 6]
                   /XStep 10 /YStep 10 /PaintProc {pop 0 0 6 6 rectfill} >> matrix makepattern def
                [/Pattern [/Separation /S /DeviceGray {1 exch sub}]] setcolorspace
                false setoverprint 1 p setcolor 0 0 10 20 rectfill
                true setoverprint 1 p setcolor 10 0 10 20 rectfill
                """;
        for(int level=2;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            for(var page:List.of(vm.render(program),vm.renderStreaming(program))){
                var cyan=new InkPlateRenderer("Cyan",1,1000).render(page,VIEW);
                var spot=new InkPlateRenderer("S",1,1000).render(page,VIEW);
                assertEquals(255,cyan.getRGB(3,6)&255);
                assertEquals(0,cyan.getRGB(13,6)&255);
                assertEquals(0,spot.getRGB(3,6)&255);
                assertEquals(0,spot.getRGB(13,6)&255);
                assertEquals(255,spot.getRGB(8,6)&255);
                assertEquals(0,cyan.getRGB(8,6)&255);
            }
        }
    }

    @Test void smoothMaskPreservesHardColorEdgeAndRawKeyUsesAllPlanes(){
        var vm=new Interpreter(100000,new PortableTrueType(),100000,100000,100000,
                null,null,null,null,Interpreter.MaskSampling.HONOR_HINT,null).withLanguageLevel(LanguageLevel.LEVEL_3);
        String mask="""
                20 20 scale << /ImageType 3 /InterleaveType 3
                  /DataDict << /ImageType 1 /Width 2 /Height 1 /ImageMatrix [2 0 0 -1 0 1]
                    /BitsPerComponent 8 /Decode [0 1] /DataSource <00ff> >>
                  /MaskDict << /ImageType 1 /Width 2 /Height 1 /ImageMatrix [2 0 0 -1 0 1]
                    /BitsPerComponent 1 /Interpolate true /Decode [1 0] /DataSource <40> >> >> image
                """;
        var edge=vm.render(mask).drawings().getFirst().raster();
        assertEquals(115,edge.sample(9,10,3));
        assertEquals(140,edge.sample(10,10,3));
        assertEquals(0,edge.sample(9,10,0));
        assertEquals(255,edge.sample(10,10,0));
        String key="""
                /DeviceRGB setcolorspace << /ImageType 4 /Width 3 /Height 1 /ImageMatrix [3 0 0 -1 0 1]
                  /BitsPerComponent 8 /Decode [1 0 1 0 1 0] /MaskColor [0 1 2 3 4 5]
                  /Interpolate true /MultipleDataSources true /DataSource [<000100> <020302> <040506>] >> image
                """;
        var keyed=vm.renderStreaming(key).drawings().getFirst().raster();
        assertTrue(keyed.interpolate());
        assertEquals(0,keyed.sample(0,0,3));
        assertEquals(0,keyed.sample(1,0,3));
        assertEquals(255,keyed.sample(2,0,3));
    }

    @Test void strokeAndOutlineUseTheSameDeviceGridWithoutChangingRequestedWidth(){
        for(int level=2;level<=3;level++){
            var vm=raster(level);
            String line="initmatrix true setstrokeadjust .24 setlinewidth 1 4.1 moveto 9 4.1 lineto ";
            var mark=vm.render(line+"stroke").drawings().getFirst();
            assertEquals(.5,mark.lineWidth(),1e-10);
            assertEquals(24.25,((GraphicsModel.Move)mark.path().getFirst()).point().y(),1e-10);
            var unadjusted=vm.render(line+"false setstrokeadjust stroke").drawings().getFirst();
            assertEquals(.24,unadjusted.lineWidth(),1e-10);
            assertEquals(24.1,((GraphicsModel.Move)unadjusted.path().getFirst()).point().y(),1e-10);
            assertEquals(List.of(1d,4d,9d,4.5d,.24),vm.execute(line+"strokepath pathbbox currentlinewidth"));
            for(double width:List.of(.74,.76,1.26)){
                var page=vm.renderStreaming("true setstrokeadjust "+width+" setlinewidth 3.1 1 5 7 rectstroke");
                var rectangle=page.drawings().getFirst();
                double pixels=Math.round(width*2);
                assertEquals(pixels/2,rectangle.lineWidth(),1e-10);
                var corner=((GraphicsModel.Move)rectangle.path().getFirst()).point();
                assertEquals((pixels%2)/2,(corner.x()*2)%1,1e-10);
            }
        }
    }

    @Test void aNonuniformPenFitsTheDeviceNormalAndPreservesTheCurrentWidth(){
        for(int level=2;level<=3;level++){
            var vm=raster(level);
            String prefix="true setstrokeadjust 2 3 scale .21 setlinewidth 1 1 moveto ";
            var h=vm.render(prefix+"4 1 lineto stroke").drawings().getFirst();
            var v=vm.renderStreaming(prefix+"1 4 lineto stroke").drawings().getFirst();
            assertEquals(1d/6,h.lineWidth(),1e-10);
            assertEquals(1d/4,v.lineWidth(),1e-10);
            var d=vm.render(prefix+"4 3 lineto stroke").drawings().getFirst();
            assertEquals(1,d.lineWidth()*Math.sqrt(6.5)*2,1e-10);
            assertEquals(List.of(.21),vm.execute(prefix+"4 3 lineto stroke currentlinewidth"));
        }
    }

    @Test void scalarMeshAppliesTheTintAfterInterpolation(){
        var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_3);
        String mesh="""
                << /ShadingType 5 /ColorSpace [/Separation /S /DeviceGray {dup mul}]
                   /VerticesPerRow 2 /DataSource [0 0 0 20 0 1 0 20 0 20 20 1] >> shfill
                """;
        for(var page:List.of(vm.render(mesh),vm.renderStreaming(mesh))){
            var shading=assertInstanceOf(MeshShading.class,page.drawings().getFirst().shading());
            assertEquals(.25,shading.function().component(.5,0),1e-5);
            // Averaging the converted vertices would instead give mid-gray.
            assertEquals(64,shading.raster(0,0,20,20,1,1,1).sample(0,0,0));
        }
    }

    @Test void obliqueStrokesKeepTheirSlopeAndFitOnePixelAtSixHundredDpi(){
        double scale=600d/72;
        for(int level=2;level<=3;level++){
            var vm=new Interpreter(100000,new PortableTrueType(),1000000,1000000,1000000,
                    null,null,null,null,Interpreter.MaskSampling.HONOR_HINT,new Interpreter.RasterDevice(0,0,scale,100,100))
                    .withLanguageLevel(LanguageLevel.of(level));
            String line=".04 setlinewidth 1 1 moveto 7 9 lineto ";
            var off=vm.render("false setstrokeadjust "+line+"stroke").drawings().getFirst();
            var on=vm.renderStreaming("true setstrokeadjust "+line+"stroke").drawings().getFirst();
            assertEquals(.04,off.lineWidth(),1e-12);
            assertEquals(1,on.lineWidth()*scale,1e-12);
            assertEquals(off.path(),on.path());
            // instroke addresses a whole raster pixel. The closest corner
            // of each test pixel lies .056 and .152 points from the line.
            String points="3.9 5.1 instroke 3.78 5.1 instroke";
            assertEquals(List.of(true,false),vm.executeObjects("true setstrokeadjust "+line+points));
            assertEquals(List.of(false,false),vm.executeObjects("false setstrokeadjust "+line+points));
        }
    }

    @Test void cubicEndTangentsFollowTheFittedAnchorsInMixedPaths(){
        String path="initmatrix .2 setlinewidth 1 4.1 moveto 2 4.1 lineto 4 4.1 6.1 6 6.1 8 curveto 9 10 lineto ";
        for(int level=2;level<=3;level++){
            var vm=raster(level);
            var fitted=vm.render("true setstrokeadjust "+path+"stroke").drawings().getFirst();
            var original=vm.renderStreaming("false setstrokeadjust "+path+"stroke").drawings().getFirst();
            assertEquals(.5,fitted.lineWidth());
            assertEquals(.2,original.lineWidth(),1e-12);
            var start=((GraphicsModel.Line)fitted.path().get(1)).point();
            var curve=(GraphicsModel.Curve)fitted.path().get(2);
            assertEquals(24.25,start.y());
            assertEquals(start.y(),curve.first().y());
            assertEquals(2,curve.first().x()-start.x());
            assertEquals(16.25,curve.end().x());
            assertEquals(curve.end().x(),curve.second().x());
            assertEquals(2,curve.end().y()-curve.second().y());
            assertEquals(original.path().get(3),fitted.path().get(3));
            assertEquals(List.of(9d,10d,.2),vm.execute("true setstrokeadjust "+path+"gsave stroke grestore currentpoint currentlinewidth"));
        }
    }

    @Test void closedCubicSharesItsIncomingAndOutgoingTangentConstraints(){
        String path="true setstrokeadjust .9 setlinewidth 2.1 3.1 moveto 6 3.1 2.1 8 2.1 3.1 curveto closepath stroke";
        for(int level=2;level<=3;level++){
            var vm=raster(level);
            var ordinary=vm.renderStreaming(path).drawings().getFirst();
            assertEquals(1,ordinary.lineWidth());
            var start=((GraphicsModel.Move)ordinary.path().getFirst()).point();
            var curve=(GraphicsModel.Curve)ordinary.path().get(1);
            assertEquals(new GraphicsModel.Point(2,3),start);
            assertEquals(start,curve.end());
            assertEquals(start.y(),curve.first().y());
            assertEquals(start.x(),curve.second().x());
            var stretched=vm.render("2 1 scale "+path).drawings().getFirst();
            assertEquals(.9,stretched.lineWidth());
            assertEquals(GraphicsModel.Paint.FILL,stretched.paint());
            assertTrue(stretched.path().size()>12);
            var unadjusted=vm.render("2 1 scale "+path.replace("true","false")).drawings().getFirst();
            assertEquals(GraphicsModel.Paint.STROKE,unadjusted.paint());
            assertEquals(new GraphicsModel.Point(4.2,3.1),((GraphicsModel.Move)unadjusted.path().getFirst()).point());
        }
    }
}
